package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.projectiles.SwordProjectile;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.init.ModTags;
import com.Polarice3.Goety.utils.ItemHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.PlayerCaster;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCut;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectToss;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.Set;

public final class SchoolMagicSword {
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "magic_sword_book");
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "magic_sword_impact");
    private static final String PLAN = CAST.toString();
    private static final Set<AbstractAugment> CUT_ALLOWED = Set.of(AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE);

    private SchoolMagicSword() {}

    private static final class CastState implements IContextAttachment {
        final ItemStack swordCopy;
        final ItemStack liveSword;
        boolean consumed;

        CastState(ItemStack liveSword) {
            this.liveSword = liveSword;
            this.swordCopy = liveSword.isEmpty() ? ItemStack.EMPTY : liveSword.copy();
        }

        @Override public ResourceLocation id() { return CAST; }
    }

    private static final class Strike implements IContextAttachment {
        final HitResult hit;
        final int tossIndex;
        final int cutIndex;
        @Nullable BookSword sword;

        Strike(HitResult hit, int tossIndex, int cutIndex, BookSword sword) {
            this.hit = hit;
            this.tossIndex = tossIndex;
            this.cutIndex = cutIndex;
            this.sword = sword;
        }

        @Override public ResourceLocation id() { return IMPACT; }
    }

    private static int tossIndex(Spell spell) {
        int i = GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.ILL);
        if (i < 0 || i + 1 >= spell.recipe.size() || !EffectToss.INSTANCE.isEnabled()
                || spell.recipe.get(i) != EffectToss.INSTANCE) return -1;
        return GoetySchoolGlyphs.markedSchoolAt(spell, i + 1, EffectCut.INSTANCE, GoetySchoolGlyphs.ILL, CUT_ALLOWED) ? i : -1;
    }

    private static boolean isShootable(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof SwordItem || stack.is(ModTags.Items.MAGIC_SWORD_SHOOTABLE));
    }

    private static ItemStack findHeldSword(ServerPlayer owner) {
        if (isShootable(owner.getMainHandItem())) return owner.getMainHandItem();
        if (isShootable(owner.getOffhandItem())) return owner.getOffhandItem();
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && tossIndex(event.spell) >= 0) {
            event.context.attachments.put(CAST, new CastState(findHeldSword(owner)));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() == SwordProjectile.class && entity.getPersistentData().contains(PLAN, Tag.TAG_COMPOUND)) {
            CompoundTag saved = entity.saveWithoutId(new CompoundTag());
            BlockPos pos = entity.blockPosition();
            event.setCanceled(true);
            var server = level.getServer();
            server.tell(new TickTask(server.getTickCount(), () -> {
                if (server.getLevel(level.dimension()) != level || !level.hasChunkAt(pos)) return;
                BookSword sword = new BookSword(level);
                sword.load(saved);
                CompoundTag plan = sword.getPersistentData().getCompound(PLAN);
                sword.until = plan.getLong("until");
                sword.spent = plan.getBoolean("spent");
                if (level.getGameTime() <= sword.until) level.addFreshEntity(sword);
            }));
            return;
        }
        if (event.loadedFromDisk() || entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner) || tossIndex(resolver.spell) < 0) return;
        CastState state = resolver.spellContext.getAttachment(CAST);
        if (state == null) return;
        if (state.swordCopy.isEmpty()) {
            if (!state.consumed) {
                state.consumed = true;
                ModSpells.SWORD.playSound(level, owner, SoundEvents.FIRE_EXTINGUISH, 1.0F, 1.0F);
            }
            return;
        }
        if (!state.consumed) {
            state.consumed = true;
            if (MobUtil.validEntity(owner)) ItemHelper.hurtAndBreak(state.liveSword, 10, owner);
            ModSpells.SWORD.playSound(level, owner, SoundEvents.DROWNED_SHOOT, 1.0F, 1.0F);
        }

        BookSword sword = new BookSword(level);
        sword.setItem(state.swordCopy);
        sword.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        sword.moveTo(shot.getX(), shot.getY(), shot.getZ(), shot.getYRot(), shot.getXRot());
        sword.setOwner(owner);
        sword.setNoGravity(true);
        sword.setDeltaMovement(shot.getDeltaMovement());
        sword.until = level.getGameTime() + shot.getExpirationTime();
        shot.spellResolver = resolver.clone();
        shot.spellResolver.spellContext.attachments.remove(CAST);
        sword.carrier = shot;
        CompoundTag plan = new CompoundTag();
        plan.putLong("until", sword.until);
        plan.put("spell", resolver.spell.serialize());
        plan.put("book", resolver.spellContext.getCasterTool().save(new CompoundTag()));
        plan.put("flags", resolver.spellContext.tag.copy());
        sword.getPersistentData().put(PLAN, plan);
        event.setCanceled(true);
        level.addFreshEntity(sword);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveEffects(EffectResolveEvent.Pre event) {
        if ((event.resolveEffect != EffectToss.INSTANCE && event.resolveEffect != EffectCut.INSTANCE)
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int toss = tossIndex(event.spell);
        if (toss < 0) return;
        int index = event.context.getCurrentIndex() - 1;
        if (event.resolveEffect == EffectToss.INSTANCE && index == toss) {
            event.setCanceled(true); // Never drop items from the player's inventory for a Magic Sword phrase.
            return;
        }
        if (event.resolveEffect != EffectCut.INSTANCE || index != toss + 1) return;
        event.setCanceled(true); // Never shear entities or strip blocks for a Magic Sword phrase.
        Strike strike = event.context.getAttachment(IMPACT);
        if (strike == null || strike.sword == null || strike.hit != event.rayTraceResult || strike.cutIndex != index) return;
        BookSword sword = strike.sword;
        strike.sword = null;
        if (!(sword.getOwner() instanceof ServerPlayer swordOwner) || swordOwner != owner
                || !owner.isAlive() || owner.serverLevel() != level) return;
        float extraDamage = (float) (EffectCut.INSTANCE.AMP_VALUE.get() * event.spellStats.getAmpMultiplier());
        sword.nativeHit(strike.hit, extraDamage);
    }

    private static final class BookSword extends SwordProjectile {
        @Nullable private EntityProjectileSpell carrier;
        private long until;
        private boolean spent;
        private float extraDamage;

        BookSword(ServerLevel level) {
            super(ModEntityType.SWORD.get(), level);
        }

        @Override
        public void tick() {
            if (level().getGameTime() > until || (spent && !inGround)) {
                discard();
                return;
            }
            Vec3 motion = getDeltaMovement();
            super.tick();
            if (!spent && !inGround && !isRemoved()) setDeltaMovement(motion);
        }

        void nativeHit(HitResult hit, float bonusDamage) {
            this.extraDamage = bonusDamage;
            super.onHit(hit);
        }

        @Override
        protected void onHitEntity(EntityHitResult pResult) {
            Entity target = pResult.getEntity();
            float damage = 6.0F;
            float knockback = 0.0F;
            int fireAspect = 0;
            Entity owner = this.getOwner();
            ItemStack item = this.getItem();
            if (item.getItem() instanceof SwordItem swordItem) {
                damage = swordItem.getDamage();
            }
            if (!item.isEmpty()) {
                knockback += item.getEnchantmentLevel(Enchantments.KNOCKBACK);
                fireAspect = item.getEnchantmentLevel(Enchantments.FIRE_ASPECT);
            }
            if (target instanceof LivingEntity living) {
                damage += EnchantmentHelper.getDamageBonus(item, living.getMobType());
            }
            damage = Math.max(1.0F, damage + this.extraDamage);
            DamageSource source = ModDamageSource.sword(this, owner == null ? this : owner);
            if (owner instanceof Player player) {
                source = this.damageSources().playerAttack(player);
            } else if (owner instanceof Mob mob) {
                source = this.damageSources().mobAttack(mob);
            }
            if (target.hurt(source, damage)) {
                if (target instanceof LivingEntity livingTarget) {
                    if (owner instanceof LivingEntity livingOwner) {
                        EnchantmentHelper.doPostHurtEffects(livingTarget, livingOwner);
                        EnchantmentHelper.doPostDamageEffects(livingOwner, livingTarget);
                        ItemHelper.setItemEffect(item, livingTarget);
                    }
                    if (knockback > 0) {
                        double dx = this.getX() - livingTarget.getX();
                        double dz = this.getZ() - livingTarget.getZ();
                        livingTarget.knockback(knockback * 0.5F, dx, dz);
                    }
                    if (fireAspect > 0) {
                        livingTarget.setSecondsOnFire(fireAspect * 4);
                    }
                    this.doPostHurtEffects(livingTarget);
                }
            }
            this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.0F);
        }

        @Override
        protected void onHit(HitResult hit) {
            if (spent || hit.getType() == HitResult.Type.MISS || !(level() instanceof ServerLevel level)) return;
            if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.serverLevel() != level) {
                discard();
                return;
            }
            CompoundTag plan = getPersistentData().getCompound(PLAN);
            if (carrier == null) {
                Spell spell = Spell.fromTag(plan.getCompound("spell"));
                SpellContext context = new SpellContext(level, spell, owner, new PlayerCaster(owner), ItemStack.of(plan.getCompound("book")));
                context.tag = plan.getCompound("flags").copy();
                carrier = new EntityProjectileSpell(level, new SpellResolver(context));
            }
            if (!GoetySchoolGlyphs.rootPlayerBook(carrier.spellResolver.spellContext, owner)) {
                discard();
                return;
            }
            carrier.setPos(position());
            carrier.setDeltaMovement(getDeltaMovement());
            if (MinecraftForge.EVENT_BUS.post(new SpellProjectileHitEvent(carrier, hit))) return;
            SpellResolver resolver = carrier.spellResolver;
            int toss = tossIndex(resolver.spell);
            Strike strike = new Strike(hit, toss, toss + 1, this);
            resolver.spellContext.attachments.put(IMPACT, strike);
            spent = true;
            plan.putBoolean("spent", true);
            plan.remove("book");
            plan.remove("spell");
            plan.remove("flags");
            try {
                resolver.onResolveEffect(level, hit);
            } finally {
                strike.sword = null;
                resolver.spellContext.attachments.remove(IMPACT);
                carrier = null;
                if (inGround) setNoGravity(false);
                else if (!isRemoved()) discard();
            }
        }
    }
}
