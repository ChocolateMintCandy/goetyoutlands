package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.HellBlast;
import com.Polarice3.Goety.common.entities.projectiles.Lavaball;
import com.Polarice3.Goety.common.entities.projectiles.MagmaBomb;
import com.Polarice3.Goety.common.entities.projectiles.ModWitherSkull;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.CuriosFinder;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectAnimate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWither;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * Nether-school direct projectile replacements:
 * - Lavaball:     Projectile -> Explosion + NETHER
 * - Magma Bomb:   Projectile -> Explosion -> Animate Block + NETHER
 * - Wither Skull: Projectile -> Wither + NETHER
 */
public final class SchoolNetherProjectiles {
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "nether_projectile_cast");
    private static final double BASE_PROJECTILE_SPEED = 0.75D;

    private static final Set<AbstractAugment> EXPLOSION_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE);
    private static final Set<AbstractAugment> ANIMATE_ALLOWED = Set.of(
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);
    private static final Set<AbstractAugment> WITHER_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolNetherProjectiles() {}

    private enum Kind { LAVABALL, MAGMA_BOMB, WITHER_SKULL }

    private record Match(Kind kind, int firstIndex, int secondIndex) {}

    private static final class CastState implements IContextAttachment {
        final boolean crouching;
        boolean sounded;

        CastState(boolean crouching) {
            this.crouching = crouching;
        }

        @Override public ResourceLocation id() { return CAST; }
    }

    @Nullable
    private static Match match(Spell spell) {
        int i = GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.NETHER);
        if (i < 0 || i >= spell.recipe.size()) return null;
        var first = spell.recipe.get(i);

        if (first == EffectExplosion.INSTANCE && EffectExplosion.INSTANCE.isEnabled()) {
            if (GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectExplosion.INSTANCE, GoetySchoolGlyphs.NETHER, EXPLOSION_ALLOWED)) {
                return new Match(Kind.LAVABALL, i, -1);
            }
            int j = i + 1;
            while (j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug) {
                if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return null;
                j++;
            }
            if (j < spell.recipe.size() && spell.recipe.get(j) == EffectAnimate.INSTANCE
                    && GoetySchoolGlyphs.markedSchoolAt(spell, j, EffectAnimate.INSTANCE, GoetySchoolGlyphs.NETHER, ANIMATE_ALLOWED)) {
                return new Match(Kind.MAGMA_BOMB, i, j);
            }
            return null;
        }

        if (first == EffectWither.INSTANCE
                && GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectWither.INSTANCE, GoetySchoolGlyphs.NETHER, WITHER_ALLOWED)) {
            return new Match(Kind.WITHER_SKULL, i, -1);
        }
        return null;
    }

    private static int countAugment(Spell spell, int effectIndex, AbstractAugment target) {
        int count = 0;
        for (int j = effectIndex + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug == target) count++;
        }
        return count;
    }

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && match(event.spell) != null) {
            event.context.attachments.put(CAST, new CastState(owner.isShiftKeyDown() || owner.isCrouching()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        Match m = match(resolver.spell);
        if (m == null) return;
        CastState state = resolver.spellContext.getAttachment(CAST);
        if (state == null) return;

        Vec3 motion = shot.getDeltaMovement();
        Vec3 dir = motion.lengthSqr() > 1.0E-6 ? motion.normalize() : owner.getViewVector(1.0F);
        int speedMod = 0;
        for (int i = 1; i < m.firstIndex(); i++) {
            var part = resolver.spell.recipe.get(i);
            if (part == AugmentAccelerate.INSTANCE) speedMod++;
            else if (part == AugmentDecelerate.INSTANCE) speedMod--;
        }

        Entity spawned;
        switch (m.kind()) {
            case LAVABALL -> {
                int amp = countAugment(resolver.spell, m.firstIndex(), AugmentAmplify.INSTANCE)
                        - countAugment(resolver.spell, m.firstIndex(), AugmentDampen.INSTANCE);
                int aoe = countAugment(resolver.spell, m.firstIndex(), AugmentAOE.INSTANCE);
                float extraPower = aoe * 0.5F;
                AbstractHurtingProjectile proj;
                if (CuriosFinder.hasUnholySet(owner)) {
                    HellBlast blast = new HellBlast(shot.getX(), shot.getY(), shot.getZ(), dir.x, dir.y, dir.z, level);
                    blast.setExtraDamage(amp);
                    blast.setRadius(Math.max(0.5F, blast.getRadius() + extraPower));
                    proj = blast;
                } else {
                    Lavaball lavaball = new Lavaball(level, shot.getX(), shot.getY(), shot.getZ(), dir.x, dir.y, dir.z);
                    lavaball.setDangerous(!state.crouching);
                    lavaball.setExtraDamage(amp);
                    lavaball.setExplosionPower(Math.max(0.5F, lavaball.getExplosionPower() + extraPower));
                    proj = lavaball;
                }
                proj.setOwner(owner);
                applyFlight(proj, motion, dir);
                spawned = proj;
            }
            case MAGMA_BOMB -> {
                int amp = countAugment(resolver.spell, m.firstIndex(), AugmentAmplify.INSTANCE)
                        - countAugment(resolver.spell, m.firstIndex(), AugmentDampen.INSTANCE);
                int aoe = countAugment(resolver.spell, m.firstIndex(), AugmentAOE.INSTANCE);
                int dur = countAugment(resolver.spell, m.secondIndex(), AugmentExtendTime.INSTANCE)
                        - countAugment(resolver.spell, m.secondIndex(), AugmentDurationDown.INSTANCE);
                MagmaBomb bomb = new MagmaBomb(owner, level);
                bomb.setPos(shot.getX(), shot.getY(), shot.getZ());
                bomb.setExtraDamage(amp);
                bomb.setExplosionPower(Math.max(1.0F, 3.0F + aoe * 0.5F));
                bomb.setDuration(Math.max(0, dur));
                bomb.setStaff(false);
                float throwSpeed = Mth.clamp(1.5F + speedMod * 0.25F, 0.5F, 3.0F);
                bomb.setDeltaMovement(dir.scale(throwSpeed));
                spawned = bomb;
            }
            case WITHER_SKULL -> {
                int amp = countAugment(resolver.spell, m.firstIndex(), AugmentAmplify.INSTANCE)
                        - countAugment(resolver.spell, m.firstIndex(), AugmentDampen.INSTANCE);
                ModWitherSkull skull = new ModWitherSkull(shot.getX(), shot.getY(), shot.getZ(), dir.x, dir.y, dir.z, level);
                skull.setOwner(owner);
                skull.setDangerous(state.crouching);
                skull.setExtraDamage(amp);
                applyFlight(skull, motion, dir);
                spawned = skull;
            }
            default -> {
                return;
            }
        }

        event.setCanceled(true);
        if (level.addFreshEntity(spawned) && !state.sounded) {
            state.sounded = true;
            float pitch = (level.random.nextFloat() - level.random.nextFloat()) * 0.2F + 1.0F;
            switch (m.kind()) {
                case LAVABALL -> ModSpells.LAVABALL.playSound(level, owner, SoundEvents.GHAST_SHOOT, 2.0F, pitch);
                case MAGMA_BOMB -> ModSpells.MAGMA_BOMB.playSound(level, owner, ModSounds.CAST_SPELL.get());
                case WITHER_SKULL -> ModSpells.WITHER_SKULL.playSound(level, owner, SoundEvents.WITHER_SHOOT, 2.0F, pitch);
            }
        }
    }

    private static void applyFlight(AbstractHurtingProjectile proj, Vec3 motion, Vec3 dir) {
        Vec3 velocity = motion.lengthSqr() > 1.0E-6 ? motion : dir.scale(BASE_PROJECTILE_SPEED);
        proj.setDeltaMovement(velocity);
        double scale = velocity.length() / BASE_PROJECTILE_SPEED;
        proj.xPower = dir.x * 0.1D * scale;
        proj.yPower = dir.y * 0.1D * scale;
        proj.zPower = dir.z * 0.1D * scale;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void cancelFallback(EffectResolveEvent.Pre event) {
        if ((event.resolveEffect != EffectExplosion.INSTANCE && event.resolveEffect != EffectAnimate.INSTANCE
                && event.resolveEffect != EffectWither.INSTANCE)
                || !(event.world instanceof ServerLevel) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        Match m = match(event.spell);
        if (m == null) return;
        int idx = event.context.getCurrentIndex() - 1;
        if (idx == m.firstIndex() || (m.secondIndex() >= 0 && idx == m.secondIndex())) {
            event.setCanceled(true);
        }
    }
}
