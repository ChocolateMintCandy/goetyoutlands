package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.Summoned;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.NecromancerServant;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.utils.MobUtil;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.compat.ars.ArchmageArsCombat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Predicate;

import static com.mint.goetyoutlands.Config.ARCHMAGE_NECROMANCER;

public class ArchmageNecromancerServant extends NecromancerServant {
    private static final double FOLLOW_RANGE = 32.0D;
    private static final String ESSENCES_TAG = "RunicEssences";
    private static final String[] ATTUNEMENTS = {"water", "fire", "earth", "air"};
    private boolean resolvingDeath;
    private int unlockedEssences;
    private boolean fixedRunicSummon;

    public ArchmageNecromancerServant(EntityType<? extends ArchmageNecromancerServant> type, Level level) {
        super(type, level);
        if (!level.isClientSide) {
            applyCombatAttributes();
            setHealth(getMaxHealth());
        }
    }

    public static AttributeSupplier.Builder setCustomAttributes() {
        return NecromancerServant.setCustomAttributes()
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE)
                .add(Attributes.MAX_HEALTH, ARCHMAGE_NECROMANCER.baseHealth.getDefault())
                .add(Attributes.ATTACK_DAMAGE, ARCHMAGE_NECROMANCER.baseAttackDamage.getDefault());
    }

    private void applyCombatAttributes() {
        MobUtil.setBaseAttributes(getAttribute(Attributes.FOLLOW_RANGE), FOLLOW_RANGE);
        MobUtil.setBaseAttributes(getAttribute(Attributes.MAX_HEALTH), ARCHMAGE_NECROMANCER.maxHealthForLevel(getNecroLevel()));
        MobUtil.setBaseAttributes(getAttribute(Attributes.ATTACK_DAMAGE), ARCHMAGE_NECROMANCER.baseAttackDamage.get());
    }

    @Override
    public void setConfigurableAttributes() {
        super.setConfigurableAttributes();
        applyCombatAttributes();
    }

    @Override
    public void setNecroLevel(int rank) {
        super.setNecroLevel(rank);
        applyCombatAttributes();
        if (getHealth() > getMaxHealth()) setHealth(getMaxHealth());
    }

    @Override
    public Predicate<Entity> summonPredicate() {
        return e -> e instanceof ArchmageNecromancerServant && e.isAlive();
    }

    @Override
    public int getSummonLimit(LivingEntity owner) {
        return ARCHMAGE_NECROMANCER.summonLimit.get();
    }

    @Override
    public void soulJar() {
        // Goety calls this before Forge can cancel death. Even saving the jar would dismount the servant.
    }

    @Override
    public void die(DamageSource source) {
        if (dead || resolvingDeath) return;
        resolvingDeath = true;
        try {
            super.die(source);
            if (dead) NecromancerSoulJars.seal(this, ModEntities.ARCHMAGE_NECROMANCER_SERVANT_ID);
        } finally {
            resolvingDeath = false;
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(ESSENCES_TAG, unlockedEssences);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        unlockedEssences = tag.getInt(ESSENCES_TAG) & 15;
        fixedRunicSummon = false;
    }

    @Override
    public Summoned getSummon() {
        // Replace only the winning Goety entry, preserving its focus unlocks and roll order.
        fixedRunicSummon = false;
        Summoned rolled = super.getSummon();
        if (rolled.getType() == ModEntityType.BLACKGUARD_SERVANT.get()) {
            RunicBlackguardServant guard = ModEntities.RUNIC_BLACKGUARD_SERVANT.get().create(level());
            if (guard != null) {
                guard.setAttunement(rollAttunement());
                fixedRunicSummon = true;
                return guard;
            }
        }
        if (rolled.getType() == ModEntityType.VANGUARD_SERVANT.get()) {
            RunicVanguardServant vanguard = ModEntities.RUNIC_VANGUARD_SERVANT.get().create(level());
            if (vanguard != null) {
                vanguard.setAttunement(rollAttunement());
                fixedRunicSummon = true;
                return vanguard;
            }
        }
        if (rolled.getType() != ModEntityType.ZOMBIE_SERVANT.get()) return rolled;
        return WildenPool.roll(level());
    }

    @Override
    public boolean summonVariants() {
        // The idle summon goal otherwise recreates the entity and loses its chosen attunement.
        return !fixedRunicSummon && super.summonVariants();
    }

    private String rollAttunement() {
        int choices = Integer.bitCount(unlockedEssences);
        if (choices == 0) return "none";
        int choice = choices == 1 ? 0 : level().random.nextInt(choices);
        for (int i = 0; i < ATTUNEMENTS.length; i++) {
            if ((unlockedEssences & (1 << i)) != 0 && choice-- == 0) return ATTUNEMENTS[i];
        }
        return "none";
    }

    // The soul-jar check is also used without Ars; keep GeckoLib-backed constructors off that loading path.
    private static final class WildenPool {
        private static Summoned roll(Level level) {
            return switch (level.random.nextInt(3)) {
                case 0 -> new WildenHunterServant(ModEntities.WILDEN_HUNTER_SERVANT.get(), level);
                case 1 -> new WildenStalkerServant(ModEntities.WILDEN_STALKER_SERVANT.get(), level);
                default -> new WildenGuardianServant(ModEntities.WILDEN_GUARDIAN_SERVANT.get(), level);
            };
        }
    }

    public static boolean isArchmageSoulJar(ItemStack stack) {
        if (!stack.is(ModItems.SOUL_JAR.get())) return false;
        CompoundTag saved = stack.getTagElement("entity");
        return saved != null && ModEntities.ARCHMAGE_NECROMANCER_SERVANT_ID.equals(saved.getString("entity"));
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        int essence = essenceBit(held);
        if (essence == 0 && hand == InteractionHand.MAIN_HAND && held.isEmpty()) {
            // Prefer feeding an offhand essence over Goety's empty-main-hand summon request.
            int offhandEssence = essenceBit(player.getOffhandItem());
            if (offhandEssence != 0) {
                held = player.getOffhandItem();
                essence = offhandEssence;
            }
        }
        if (essence != 0) {
            if (getTrueOwner() != player) return InteractionResult.PASS;
            if (!level().isClientSide && (unlockedEssences & essence) == 0) {
                unlockedEssences |= essence;
                if (!player.isCreative()) held.shrink(1);
                playLaughSound();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (held.is(ModItems.SOUL_JAR.get()) && !isArchmageSoulJar(held)) return InteractionResult.PASS;
        return super.mobInteract(player, hand);
    }

    private static int essenceBit(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        // Registry IDs avoid loading optional Ars item classes from the legacy soul-jar check.
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || !"ars_nouveau".equals(id.getNamespace())) return 0;
        return switch (id.getPath()) {
            case "water_essence" -> 1;
            case "fire_essence" -> 2;
            case "earth_essence" -> 4;
            case "air_essence" -> 8;
            default -> 0;
        };
    }

    @Override
    public void avoidGoal(int priority) {
        // Keep ranged attacks and summoning active at close range instead of registering a retreat goal.
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (level() instanceof ServerLevel server) {
            ArchmageArsCombat.fire(server, this, target);
        }
    }
}
