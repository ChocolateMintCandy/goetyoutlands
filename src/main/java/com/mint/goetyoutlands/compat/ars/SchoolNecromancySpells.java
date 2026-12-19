package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.Summoned;
import com.Polarice3.Goety.common.entities.ally.undead.HauntedSkull;
import com.Polarice3.Goety.common.entities.ally.undead.PhantomServant;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.VanguardServant;
import com.Polarice3.Goety.common.entities.ally.undead.zombie.BlackguardServant;
import com.Polarice3.Goety.common.entities.neutral.AbstractReaper;
import com.Polarice3.Goety.common.entities.neutral.AbstractWraith;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.SoundUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentFortune;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSensitive;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSplit;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCrush;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFangs;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGlide;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarvest;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIntangible;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonUndead;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class SchoolNecromancySpells {
    private static final ResourceLocation PARAMS = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "necro_summon_params");
    private static final String RECALL = goety_outlands.MOD_ID + ":necro_ext_recall";

    private SchoolNecromancySpells() {}

    private enum Kind {
        REAPER(EffectHarvest.INSTANCE,
                Set.of(AugmentAOE.INSTANCE, AugmentPierce.INSTANCE, AugmentFortune.INSTANCE),
                EntityTypeTest.forClass(AbstractReaper.class)),
        WRAITH(EffectIntangible.INSTANCE,
                Set.of(AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentExtendTime.INSTANCE,
                        AugmentDurationDown.INSTANCE, AugmentAOE.INSTANCE, AugmentPierce.INSTANCE),
                EntityTypeTest.forClass(AbstractWraith.class)),
        PHANTOM(EffectGlide.INSTANCE,
                Set.of(AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE),
                EntityTypeTest.forClass(PhantomServant.class)),
        VANGUARD(EffectFangs.INSTANCE,
                Set.of(AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentExtendTime.INSTANCE,
                        AugmentDurationDown.INSTANCE, AugmentAccelerate.INSTANCE),
                EntityTypeTest.forClass(VanguardServant.class)),
        BLACKGUARD(EffectCrush.INSTANCE,
                Set.of(AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE,
                        AugmentPierce.INSTANCE, AugmentFortune.INSTANCE, AugmentSensitive.INSTANCE),
                EntityTypeTest.forClass(BlackguardServant.class)),
        SKULL(EffectExplosion.INSTANCE,
                Set.of(AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE),
                EntityTypeTest.forClass(HauntedSkull.class));

        final AbstractEffect marker;
        final Set<AbstractAugment> allowed;
        final EntityTypeTest<Entity, ? extends LivingEntity> entityTest;

        Kind(AbstractEffect marker, Set<AbstractAugment> allowed, EntityTypeTest<Entity, ? extends LivingEntity> entityTest) {
            this.marker = marker;
            this.allowed = allowed;
            this.entityTest = entityTest;
        }

        @Nullable
        SummonSpell spell() {
            var s = switch (this) {
                case REAPER -> ModSpells.REAPING;
                case WRAITH -> ModSpells.SPOOKY;
                case PHANTOM -> ModSpells.PHANTASM;
                case VANGUARD -> ModSpells.VANGUARD;
                case BLACKGUARD -> ModSpells.BLACKGUARD;
                case SKULL -> ModSpells.SKULL;
            };
            return s instanceof SummonSpell summon ? summon : null;
        }
    }

    private record SummonParams(int markerIndex, int split, double duration, double amp) implements IContextAttachment {
        @Override public ResourceLocation id() { return PARAMS; }
    }

    @Nullable
    private static Kind kindAt(Spell spell, int index) {
        if (index < 1 || index >= spell.recipe.size()) return null;
        var part = spell.recipe.get(index);
        for (Kind kind : Kind.values()) {
            if (part == kind.marker && GoetySchoolGlyphs.markedSchoolAt(spell, index, kind.marker, GoetySchoolGlyphs.NECROMANCY, kind.allowed)) {
                return kind;
            }
        }
        return null;
    }

    private static int markerAfterUndead(Spell spell, int undeadIndex) {
        if (undeadIndex < 1 || undeadIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectSummonUndead.INSTANCE.isEnabled() || spell.recipe.get(undeadIndex) != EffectSummonUndead.INSTANCE) return -1;
        int i = undeadIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            // Keep directly marked Summon Undead + NECROMANCY exclusively in SchoolUndeadSummons.
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return kindAt(spell, i) != null ? i : -1;
    }

    @Nullable
    private static Kind pairedKind(Spell spell, int markerIndex) {
        Kind kind = kindAt(spell, markerIndex);
        if (kind == null) return null;
        int i = markerIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return markerAfterUndead(spell, i) == markerIndex ? kind : null;
    }

    private static boolean hasExtendedSummon(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (markerAfterUndead(spell, i) >= 0) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && hasExtendedSummon(event.spell)) {
            event.context.tag.putBoolean(RECALL, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        if (event.resolveEffect == EffectSummonUndead.INSTANCE) {
            int markerIdx = markerAfterUndead(event.spell, idx);
            if (markerIdx < 0) return;
            event.setCanceled(true); // Never spawn Ars skeletons or apply Ars summoning sickness.
            int split = event.spell.getBuffsAtIndex(idx, owner, AugmentSplit.INSTANCE);
            event.context.attachments.put(PARAMS, new SummonParams(
                    markerIdx, split, event.spellStats.getDurationMultiplier(), event.spellStats.getAmpMultiplier()));
            return;
        }
        Kind kind = pairedKind(event.spell, idx);
        if (kind == null) return;
        event.setCanceled(true); // Never run native Harvest / Intangible / Glide / Fangs / Crush / Explosion.
        SummonParams params = event.context.getAttachment(PARAMS);
        event.context.attachments.remove(PARAMS);
        if (params == null || params.markerIndex != idx || !owner.isAlive() || owner.serverLevel() != level
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner) return;
        SummonSpell spell = kind.spell();
        if (spell == null) return;

        boolean recall = event.context.tag.getBoolean(RECALL);
        int limit = spell.summonLimit();
        List<LivingEntity> owned = new ArrayList<>();
        level.getEntities(kind.entityTest, e -> e.isAlive() && e instanceof IOwned o && o.getTrueOwner() == owner
                        && (recall || !MainShadows.isAnyShadow(e)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (LivingEntity mob : owned) spell.teleportServants(owner, mob);
            spell.commonResultHit(level, owner);
            return;
        }
        if (limit <= 0 || !EffectSummonUndead.INSTANCE.canSummon(owner)) return;

        double durMult = params.duration + event.spellStats.getDurationMultiplier();
        int extraLife = (int) Math.round(20.0 * EffectSummonUndead.INSTANCE.EXTEND_TIME.get() * durMult);
        int baseLife = kind == Kind.SKULL ? MathHelper.minutesToTicks(1) : MobUtil.getSummonLifespan(level);
        int life = baseLife + extraLife;
        if (life <= 0) return;

        int count = Math.min(limit - owned.size(), 1 + params.split);
        if (count <= 0 || !BlockFinder.hasChunksAt(owner)) return;
        int potency = Math.max(0, (int) Math.round(params.amp + event.spellStats.getAmpMultiplier()));
        double extraRadius = kind == Kind.SKULL ? Mth.clamp(0.5 * event.spellStats.getAoeMultiplier(), 0.0, 3.0) : 0.0;

        boolean joined = false;
        for (int i = 0; i < count; i++) {
            boolean ok = switch (kind) {
                case REAPER -> spawnGround(level, owner, spell, ModEntityType.REAPER_SERVANT.get().create(level), potency, life, false);
                case WRAITH -> spawnGround(level, owner, spell, ModEntityType.WRAITH_SERVANT.get().create(level), potency, life, true);
                case VANGUARD -> spawnGround(level, owner, spell, ModEntityType.VANGUARD_SERVANT.get().create(level), potency, life, false);
                case BLACKGUARD -> spawnGround(level, owner, spell, ModEntityType.BLACKGUARD_SERVANT.get().create(level), potency, life, false);
                case PHANTOM -> spawnPhantom(level, owner, spell, potency, life);
                case SKULL -> spawnSkull(level, owner, spell, potency, life, extraRadius);
            };
            if (ok) joined = true;
        }
        if (!joined) return;
        if (kind != Kind.SKULL) summonDown(owner, spell);
        switch (kind) {
            case REAPER, WRAITH, PHANTOM -> SoundUtil.playNecromancerSummon(owner);
            case VANGUARD, BLACKGUARD -> spell.playSound(level, owner, ModSounds.VANGUARD_SUMMON.get());
            case SKULL -> spell.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
        }
    }

    private static boolean spawnGround(ServerLevel level, ServerPlayer owner, SummonSpell spell,
                                       @Nullable Summoned mob, int potency, int life, boolean checkVariant) {
        if (mob == null) return false;
        BlockPos pos = BlockFinder.SummonRadius(owner.blockPosition(), mob, level);
        if (!available(level, pos)) return false;
        if (checkVariant) {
            var type = mob.getVariant(owner, level, pos);
            if (type != null && type != mob.getType() && type.create(level) instanceof Summoned variant) {
                mob = variant;
            }
        }
        mob.setTrueOwner(owner);
        mob.moveTo(pos, 0.0F, 0.0F);
        MobUtil.moveDownToGround(mob);
        if (!available(level, mob.blockPosition()) || !level.noCollision(mob)) return false;
        mob.setPersistenceRequired();
        mob.setLimitedLife(life);
        ForgeEventFactory.onFinalizeSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()),
                MobSpawnType.MOB_SUMMONED, null, null);
        spell.buffSummon(owner, mob, potency);
        spell.SummonSap(owner, mob);
        spell.setTarget(owner, mob);
        if (!level.addFreshEntity(mob)) return false;
        spell.uponSummon(level, owner, ItemStack.EMPTY, mob);
        spell.summonAdvancement(owner, mob);
        return true;
    }

    private static boolean spawnPhantom(ServerLevel level, ServerPlayer owner, SummonSpell spell, int potency, int life) {
        PhantomServant phantom = ModEntityType.PHANTOM_SERVANT.get().create(level);
        if (phantom == null) return false;
        BlockPos.MutableBlockPos pos = BlockFinder.SummonFlyingRadius(owner.blockPosition(), phantom, level, 15).mutable();
        if (!available(level, pos)) return false;
        int maxY = Math.min(level.getMaxBuildHeight() - 1, (int) owner.getY() + 20 + level.random.nextInt(15));
        while (pos.getY() < maxY && !level.getBlockState(pos.above()).blocksMotion()) {
            pos.move(Direction.UP);
        }
        if (!available(level, pos)) return false;
        phantom.setTrueOwner(owner);
        phantom.moveTo(pos, 0.0F, 0.0F);
        ForgeEventFactory.onFinalizeSpawn(phantom, level, level.getCurrentDifficultyAt(pos),
                MobSpawnType.MOB_SUMMONED, null, null);
        phantom.setLimitedLife(life);
        if (potency > 0) phantom.setPhantomSize(potency);
        spell.SummonSap(owner, phantom);
        spell.setTarget(owner, phantom);
        if (!level.addFreshEntity(phantom)) return false;
        spell.summonAdvancement(owner, phantom);
        return true;
    }

    private static boolean spawnSkull(ServerLevel level, ServerPlayer owner, SummonSpell spell,
                                      int potency, int life, double extraRadius) {
        BlockPos pos = owner.blockPosition().offset(-2 + level.random.nextInt(5), 1, -2 + level.random.nextInt(5));
        if (!available(level, pos)) return false;
        HauntedSkull skull = ModEntityType.HAUNTED_SKULL.get().create(level);
        if (skull == null) return false;
        skull.setTrueOwner(owner);
        skull.moveTo(pos, 0.0F, 0.0F);
        ForgeEventFactory.onFinalizeSpawn(skull, level, level.getCurrentDifficultyAt(pos),
                MobSpawnType.MOB_SUMMONED, null, null);
        skull.setBoundOrigin(pos);
        skull.setLimitedLife(life);
        spell.buffSummon(owner, skull, potency);
        skull.setExplosionPower((float) (skull.getExplosionPower() + extraRadius));
        spell.setTarget(owner, skull);
        skull.setUpgraded(false);
        if (!level.addFreshEntity(skull)) return false;
        spell.summonAdvancement(owner, skull);
        return true;
    }

    private static boolean available(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }

    private static void summonDown(ServerPlayer owner, SummonSpell spell) {
        if (!SpellConfig.SummonDown.get()) return;
        var effect = GoetyEffects.SUMMON_DOWN.get();
        var prior = owner.getEffect(effect);
        int amplifier = prior == null ? 0 : Math.min(4, prior.getAmplifier() + 1);
        if (prior != null) owner.removeEffectNoUpdate(effect);
        owner.addEffect(new MobEffectInstance(effect, spell.SummonDownDuration(), amplifier, false, false, true));
    }
}
