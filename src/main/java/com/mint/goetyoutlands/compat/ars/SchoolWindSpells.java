package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.blocks.entities.IWindPowered;
import com.Polarice3.Goety.client.particles.CircleExplodeParticleOption;
import com.Polarice3.Goety.client.particles.SmashParticleOption;
import com.Polarice3.Goety.client.particles.WindBlowParticleOption;
import com.Polarice3.Goety.common.entities.projectiles.AbstractCyclone;
import com.Polarice3.Goety.common.entities.projectiles.Cyclone;
import com.Polarice3.Goety.common.entities.projectiles.FireTornado;
import com.Polarice3.Goety.common.entities.projectiles.RazorWind;
import com.Polarice3.Goety.common.entities.projectiles.SlashProjectile;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.wind.CycloneSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.init.ModTags;
import com.Polarice3.Goety.utils.ColorUtil;
import com.Polarice3.Goety.utils.CuriosFinder;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentRandomize;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSensitive;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectKnockback;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPull;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRotate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWindshear;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * Wind-school linkages completing the Wind roster:
 * - Cyclone:    Projectile -> Rotate -> Pull + WIND
 * - Razor Wind: Projectile -> Wind Shear + WIND
 * - Wind Blast: Touch -> Knockback + WIND
 * - Trembling:  Self -> Knockback + WIND
 */
public final class SchoolWindSpells {
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "wind_projectile_cast");

    private static final Set<AbstractAugment> PULL_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE,
            AugmentPierce.INSTANCE, AugmentSensitive.INSTANCE);
    private static final Set<AbstractAugment> WINDSHEAR_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentRandomize.INSTANCE);
    private static final Set<AbstractAugment> KNOCKBACK_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE,
            AugmentPierce.INSTANCE, AugmentSensitive.INSTANCE);

    private SchoolWindSpells() {}

    private enum ProjKind { CYCLONE, RAZOR_WIND }

    private record ProjMatch(ProjKind kind, int firstIndex, int secondIndex) {}

    private static final class CastState implements IContextAttachment {
        boolean sounded;
        @Override public ResourceLocation id() { return CAST; }
    }

    @Nullable
    private static ProjMatch matchProjectile(Spell spell) {
        int i = GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.WIND);
        if (i < 0 || i >= spell.recipe.size()) return null;
        var first = spell.recipe.get(i);

        if (first == EffectRotate.INSTANCE && EffectRotate.INSTANCE.isEnabled()
                && i + 1 < spell.recipe.size() && spell.recipe.get(i + 1) == EffectPull.INSTANCE
                && GoetySchoolGlyphs.markedSchoolAt(spell, i + 1, EffectPull.INSTANCE, GoetySchoolGlyphs.WIND, PULL_ALLOWED)) {
            return new ProjMatch(ProjKind.CYCLONE, i, i + 1);
        }

        if (first == EffectWindshear.INSTANCE
                && GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectWindshear.INSTANCE, GoetySchoolGlyphs.WIND, WINDSHEAR_ALLOWED)) {
            return new ProjMatch(ProjKind.RAZOR_WIND, i, -1);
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
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.WIND.isEnabled()
                && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && matchProjectile(event.spell) != null) {
            event.context.attachments.put(CAST, new CastState());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onProjectileSpawn(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        ProjMatch m = matchProjectile(resolver.spell);
        if (m == null) return;
        CastState state = resolver.spellContext.getAttachment(CAST);
        if (state == null) return;

        int speedMod = 0;
        for (int i = 1; i < m.firstIndex(); i++) {
            var part = resolver.spell.recipe.get(i);
            if (part == AugmentAccelerate.INSTANCE) speedMod++;
            else if (part == AugmentDecelerate.INSTANCE) speedMod--;
        }
        Vec3 dir = shot.getDeltaMovement().lengthSqr() > 1.0E-6 ? shot.getDeltaMovement().normalize() : owner.getViewVector(1.0F);

        Entity spawned;
        if (m.kind() == ProjKind.CYCLONE) {
            int amp = Math.max(0, countAugment(resolver.spell, m.secondIndex(), AugmentAmplify.INSTANCE)
                    - countAugment(resolver.spell, m.secondIndex(), AugmentDampen.INSTANCE));
            int aoe = countAugment(resolver.spell, m.secondIndex(), AugmentAOE.INSTANCE);
            LivingEntity target = ModSpells.CYCLONE instanceof CycloneSpell cyc ? cyc.getTarget(owner) : null;
            Vec3 aim = dir;
            if (target != null && m.firstIndex() == 1) {
                aim = new Vec3(target.getX() - owner.getX(), target.getY(0.5D) - owner.getY(0.5D), target.getZ() - owner.getZ());
            }
            AbstractCyclone cyclone = CuriosFinder.hasUnholySet(owner)
                    ? new FireTornado(level, owner, aim.x, aim.y, aim.z)
                    : new Cyclone(level, owner, aim.x, aim.y, aim.z);
            cyclone.setOwner(owner);
            if (target != null) cyclone.setTarget(target);
            cyclone.setDamage(amp);
            cyclone.setTotalLife(ModSpells.CYCLONE.defaultStats().getDuration());
            cyclone.setBoltSpeed(Mth.clamp(speedMod, -3, 6));
            cyclone.setSize(Mth.clamp(1.0F + aoe * 0.25F, 0.5F, 3.0F));
            cyclone.setPos(shot.getX(), shot.getY(), shot.getZ());
            spawned = cyclone;
        } else {
            int amp = countAugment(resolver.spell, m.firstIndex(), AugmentAmplify.INSTANCE)
                    - countAugment(resolver.spell, m.firstIndex(), AugmentDampen.INSTANCE);
            float baseDamage = SpellConfig.RazorWindDamage.get().floatValue() * WandUtil.damageMultiply();
            float damage = Math.max(1.0F, baseDamage + amp);
            float slashSpeed = Mth.clamp(2.0F + speedMod * 0.35F, 0.8F, 4.0F);
            SlashProjectile razorWind = new RazorWind(level, owner);
            razorWind.setPos(shot.getX(), shot.getY(), shot.getZ());
            razorWind.slash(dir, slashSpeed);
            razorWind.setRadius(0.3F);
            razorWind.setDamage(damage);
            razorWind.setMaxLifeSpan(40);
            spawned = razorWind;
        }

        event.setCanceled(true);
        if (level.addFreshEntity(spawned) && !state.sounded) {
            state.sounded = true;
            if (m.kind() == ProjKind.CYCLONE) {
                ModSpells.CYCLONE.playSound(level, owner, 1.0F, 1.0F);
            } else {
                ModSpells.RAZOR_WIND.playSound(level, owner, ModSounds.WIND.get(), 2.0F, 1.5F);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.WIND.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        var effect = event.resolveEffect;

        // Fallback cancellation for projectile replacements.
        if (effect == EffectRotate.INSTANCE || effect == EffectPull.INSTANCE || effect == EffectWindshear.INSTANCE) {
            ProjMatch m = matchProjectile(event.spell);
            if (m != null && (idx == m.firstIndex() || (m.secondIndex() >= 0 && idx == m.secondIndex()))) {
                event.setCanceled(true);
                return;
            }
        }

        if (effect != EffectKnockback.INSTANCE
                || !GoetySchoolGlyphs.markedSchoolAt(event.spell, idx, EffectKnockback.INSTANCE, GoetySchoolGlyphs.WIND, KNOCKBACK_ALLOWED)) {
            return;
        }

        var method = event.spell.getCastMethod();
        if (method == MethodTouch.INSTANCE) {
            event.setCanceled(true); // Replace Touch Knockback with Wind Blast.
            if (owner.isAlive() && owner.serverLevel() == level) castWindBlast(level, owner, event.spellStats);
        } else if (method == MethodSelf.INSTANCE && event.rayTraceResult instanceof EntityHitResult hit && hit.getEntity() == owner) {
            event.setCanceled(true); // Replace Self Knockback with Trembling (Wind Horn).
            if (owner.isAlive() && owner.serverLevel() == level) castTrembling(level, owner, event.spellStats);
        }
    }

    private static void castWindBlast(ServerLevel level, ServerPlayer owner, SpellStats stats) {
        Vec3 lookVec = owner.getViewVector(1.0F);
        double knock = Math.max(0.25D, 1.0D + stats.getAmpMultiplier() * 0.25D);
        int range = Mth.clamp((int) Math.round(8.0D + stats.getAoeMultiplier() * 2.0D), 3, 20);

        double dist = 0.9D;
        double px = owner.getX() + lookVec.x * dist;
        double py = owner.getEyeY() + lookVec.y * dist;
        double pz = owner.getZ() + lookVec.z * dist;
        for (int i = 0; i < 16; i++) {
            double pVelocity = 0.3D + ((double) range / 10.0D);
            double velocity = pVelocity + level.random.nextDouble() * pVelocity;
            Vec3 vec3 = lookVec.scale(velocity);
            Vec3 pos = new Vec3(px, py, pz).add(
                    owner.getRandom().nextGaussian() / 2.0D,
                    owner.getRandom().nextGaussian() / 2.0D,
                    owner.getRandom().nextGaussian() / 2.0D);
            int width = level.random.nextIntBetweenInclusive(1, 4);
            float height = level.random.nextFloat() * 0.5F;
            level.sendParticles(new WindBlowParticleOption(ColorUtil.WHITE, width, height),
                    pos.x, pos.y, pos.z, 0, vec3.x, vec3.y, vec3.z, 1.0F);
        }

        HitResult pick = owner.pick(range, 1.0F, false);
        if (pick instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK
                && level.hasChunkAt(bhr.getBlockPos())) {
            BlockEntity be = level.getBlockEntity(bhr.getBlockPos());
            if (be instanceof IWindPowered windPowered) {
                windPowered.activate(MathHelper.secondsToTicks(15));
            }
        }

        Vec3 rangeVec = lookVec.scale(range);
        List<Entity> entities = level.getEntities(owner, owner.getBoundingBox().inflate(1.0D).expandTowards(rangeVec));
        for (Entity entity : entities) {
            if (owner.hasLineOfSight(entity) && !MobUtil.areAllies(entity, owner)
                    && !entity.getType().is(ModTags.EntityTypes.UNBLOWABLE_ENTITIES)) {
                MobUtil.knockBack(entity, owner, 2.0D * knock, 0.2D * knock, 2.0D * knock);
                if (entity instanceof AbstractCyclone cyclone
                        && (cyclone.getTrueOwner() == null || !MobUtil.areAllies(owner, cyclone.getTrueOwner()))) {
                    cyclone.trueRemove();
                }
            }
        }
        ModSpells.WIND_BLAST.playSound(level, owner, ModSounds.WIND_BLAST.get(), 0.3F, 1.3F);
    }

    private static void castTrembling(ServerLevel level, ServerPlayer owner, SpellStats stats) {
        int potency = Math.max(0, (int) Math.round(stats.getAmpMultiplier()));
        int radius = Mth.clamp((int) Math.round(3.0D + stats.getAoeMultiplier()), 1, 10);
        int durationTicks = MathHelper.secondsToTicks(ModSpells.TREMBLING.defaultStats().getDuration());

        ColorUtil colorUtil = new ColorUtil(0xffffff);
        level.sendParticles(new CircleExplodeParticleOption(colorUtil.red(), colorUtil.green(), colorUtil.blue(), (float) (radius * 2), radius),
                owner.getX(), owner.getY() + 0.5F, owner.getZ(), 0, 0, 0, 0, 0);
        level.sendParticles(new SmashParticleOption(colorUtil, radius, 10),
                owner.getX(), owner.getY() + 1.0D, owner.getZ(), 1, 0, 0, 0, 0);

        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius))) {
            if (living != owner && living.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(living)
                    && !MobUtil.areAllies(owner, living)) {
                double power = 4.0D + potency;
                double d0 = living.getX() - owner.getX();
                double d1 = living.getZ() - owner.getZ();
                double d2 = Math.max(d0 * d0 + d1 * d1, 0.001D);
                MobUtil.push(living, d0 / d2 * power, 0.2D, d1 / d2 * power);
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, durationTicks, potency));
                living.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, durationTicks, potency));
            }
        }
        ModSpells.TREMBLING.playSound(level, owner, ModSounds.WIND_HORN.get(), 3.0F, 1.0F);
    }
}
