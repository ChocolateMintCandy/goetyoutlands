package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.SmashParticleOption;
import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.neutral.AbstractMonolith;
import com.Polarice3.Goety.common.entities.neutral.Volcano;
import com.Polarice3.Goety.common.entities.projectiles.SmackStone;
import com.Polarice3.Goety.common.entities.util.ModFallingBlock;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.ColorUtil;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.RandomUtil;
import com.Polarice3.Goety.utils.SpellExplosion;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.EventQueue;
import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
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
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentFortune;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentRandomize;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGravity;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarm;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectKnockback;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPhantomBlock;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSnare;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectToss;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodUnderfoot;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Set;

/**
 * Geomancy-school linkages completing the Geomancy roster (alongside SchoolScatterMine):
 * - Barricade:    Projectile -> Conjure Mageblock + GEOMANCY
 * - Quaking:      Underfoot -> Launch -> [Delay] -> Harm + GEOMANCY
 * - Smack Stone:  Projectile -> Toss -> Gravity + GEOMANCY
 * - Temblor Clap: Self -> Knockback -> [Delay] -> Snare + GEOMANCY
 * - Eruption:     Projectile -> Launch -> [Delay] -> Explosion + GEOMANCY
 */
public final class SchoolGeomancySpells {
    private static final ResourceLocation BARRICADE_IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "geo_barricade_impact");
    private static final ResourceLocation ERUPTION_IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "geo_eruption_impact");
    private static final ResourceLocation ERUPTION_PARAMS = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "geo_eruption_params");
    private static final ResourceLocation QUAKE_PARAMS = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "geo_quake_params");
    private static final ResourceLocation CLAP_PARAMS = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "geo_clap_params");
    private static final ResourceLocation SMACK_CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "geo_smack_cast");
    private static final String CROUCH = goety_outlands.MOD_ID + ":geo_crouch";

    private static final Set<AbstractAugment> BARRICADE_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);
    private static final Set<AbstractAugment> HARM_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE,
            AugmentFortune.INSTANCE, AugmentRandomize.INSTANCE);
    private static final Set<AbstractAugment> GRAVITY_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE,
            AugmentPierce.INSTANCE, AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);
    private static final Set<AbstractAugment> SNARE_ALLOWED = Set.of(AugmentExtendTime.INSTANCE);
    private static final Set<AbstractAugment> EXPLOSION_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE);

    private SchoolGeomancySpells() {}

    private record HitAttachment(ResourceLocation id, HitResult hit) implements IContextAttachment {}

    private record LeadParams(ResourceLocation id, int payloadIndex, double amp, double aoe) implements IContextAttachment {}

    private static final class SmackCastState implements IContextAttachment {
        boolean sounded;
        @Override public ResourceLocation id() { return SMACK_CAST; }
    }

    // --- Matchers ---

    private static boolean isBarricadeAt(Spell spell, int index) {
        return GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.GEOMANCY) >= 0
                && GoetySchoolGlyphs.markedSchoolAt(spell, index, EffectPhantomBlock.INSTANCE, GoetySchoolGlyphs.GEOMANCY, BARRICADE_ALLOWED);
    }

    private static int smackTossIndex(Spell spell) {
        int i = GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.GEOMANCY);
        if (i < 0 || i + 1 >= spell.recipe.size() || !EffectToss.INSTANCE.isEnabled()
                || spell.recipe.get(i) != EffectToss.INSTANCE) return -1;
        return GoetySchoolGlyphs.markedSchoolAt(spell, i + 1, EffectGravity.INSTANCE, GoetySchoolGlyphs.GEOMANCY, GRAVITY_ALLOWED) ? i : -1;
    }

    private static int quakeHarmAfter(Spell spell, int launchIndex) {
        if (launchIndex < 1 || launchIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodUnderfoot.INSTANCE || !MethodUnderfoot.INSTANCE.isEnabled()
                || !EffectLaunch.INSTANCE.isEnabled() || spell.recipe.get(launchIndex) != EffectLaunch.INSTANCE) return -1;
        int i = launchIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectHarm.INSTANCE, GoetySchoolGlyphs.GEOMANCY, HARM_ALLOWED) ? i : -1;
    }

    private static boolean isQuakeHarm(Spell spell, int harmIndex) {
        int i = harmIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return quakeHarmAfter(spell, i) == harmIndex;
    }

    private static int clapSnareAfter(Spell spell, int knockbackIndex) {
        if (knockbackIndex < 1 || knockbackIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectKnockback.INSTANCE.isEnabled() || spell.recipe.get(knockbackIndex) != EffectKnockback.INSTANCE) return -1;
        int i = knockbackIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectSnare.INSTANCE, GoetySchoolGlyphs.GEOMANCY, SNARE_ALLOWED) ? i : -1;
    }

    private static boolean isClapSnare(Spell spell, int snareIndex) {
        int i = snareIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return clapSnareAfter(spell, i) == snareIndex;
    }

    private static int eruptionExplosionAfter(Spell spell, int launchIndex) {
        if (launchIndex < 1 || launchIndex >= spell.recipe.size()
                || GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.GEOMANCY) < 0
                || !EffectLaunch.INSTANCE.isEnabled() || spell.recipe.get(launchIndex) != EffectLaunch.INSTANCE) return -1;
        int i = launchIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectExplosion.INSTANCE, GoetySchoolGlyphs.GEOMANCY, EXPLOSION_ALLOWED) ? i : -1;
    }

    private static boolean isEruptionExplosion(Spell spell, int explosionIndex) {
        int i = explosionIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return eruptionExplosionAfter(spell, i) == explosionIndex;
    }

    private static boolean needsCrouch(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (isBarricadeAt(spell, i) || quakeHarmAfter(spell, i) >= 0) return true;
        }
        return false;
    }

    // --- Event Listeners ---

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer owner) || !GoetySchoolGlyphs.GEOMANCY.isEnabled()
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        if (needsCrouch(event.spell)) {
            event.context.tag.putBoolean(CROUCH, owner.isShiftKeyDown() || owner.isCrouching());
        }
        if (smackTossIndex(event.spell) >= 0) {
            event.context.attachments.put(SMACK_CAST, new SmackCastState());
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
        int toss = smackTossIndex(resolver.spell);
        if (toss < 0) return;
        SmackCastState state = resolver.spellContext.getAttachment(SMACK_CAST);
        if (state == null) return;

        int speedMod = 0;
        for (int i = 1; i < toss; i++) {
            var part = resolver.spell.recipe.get(i);
            if (part == AugmentAccelerate.INSTANCE) speedMod++;
            else if (part == AugmentDecelerate.INSTANCE) speedMod--;
        }
        int amp = 0;
        for (int j = toss + 2; j < resolver.spell.recipe.size() && resolver.spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug == AugmentAmplify.INSTANCE) amp++;
            else if (aug == AugmentDampen.INSTANCE) amp--;
        }

        Vec3 dir = shot.getDeltaMovement().lengthSqr() > 1.0E-6 ? shot.getDeltaMovement().normalize() : owner.getViewVector(1.0F);
        float speed = Mth.clamp(1.6F + speedMod * 0.25F, 0.6F, 3.2F);
        SmackStone stone = new SmackStone(owner, level);
        stone.setPos(shot.getX(), shot.getY(), shot.getZ());
        stone.setDeltaMovement(dir.scale(speed));
        stone.setOwner(owner);
        stone.setExtraDamage(amp);

        event.setCanceled(true);
        if (level.addFreshEntity(stone) && !state.sounded) {
            state.sounded = true;
            float pitch = (level.random.nextFloat() - level.random.nextFloat()) * 0.2F + 1.0F;
            ModSpells.SMACK_STONE.playSound(level, owner, SoundEvents.BASALT_PLACE, 1.0F, pitch);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberProjectileImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.GEOMANCY);
        if (first < 0) return;
        HitResult hit = event.getHitResult();
        if (hit.getType() == HitResult.Type.MISS) return;

        boolean hasBarricade = false;
        boolean hasEruption = false;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (isBarricadeAt(resolver.spell, i)) hasBarricade = true;
            if (eruptionExplosionAfter(resolver.spell, i) >= 0) hasEruption = true;
        }
        if (!hasBarricade && !hasEruption) return;

        shot.spellResolver = resolver.clone();
        var context = shot.spellResolver.spellContext;
        context.delay(null);
        if (hasBarricade) context.attachments.put(BARRICADE_IMPACT, new HitAttachment(BARRICADE_IMPACT, hit));
        if (hasEruption) {
            context.attachments.remove(ERUPTION_PARAMS);
            context.attachments.put(ERUPTION_IMPACT, new HitAttachment(ERUPTION_IMPACT, hit));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.GEOMANCY.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        var effect = event.resolveEffect;

        // Smack Stone fallback cancellation (never drop player inventory items).
        if (effect == EffectToss.INSTANCE || effect == EffectGravity.INSTANCE) {
            int toss = smackTossIndex(event.spell);
            if (toss >= 0 && (idx == toss || idx == toss + 1)) {
                event.setCanceled(true);
                return;
            }
        }

        if (effect == EffectPhantomBlock.INSTANCE && isBarricadeAt(event.spell, idx)) {
            event.setCanceled(true); // Never place Ars mageblocks for Barricade.
            castBarricade(level, owner, event);
            return;
        }

        if (effect == EffectLaunch.INSTANCE) {
            int harmIdx = quakeHarmAfter(event.spell, idx);
            if (harmIdx >= 0) {
                event.setCanceled(true); // Never launch the block underfoot for Quaking.
                event.context.attachments.put(QUAKE_PARAMS, new LeadParams(
                        QUAKE_PARAMS, harmIdx, event.spellStats.getAmpMultiplier(), event.spellStats.getAoeMultiplier()));
                return;
            }
            int expIdx = eruptionExplosionAfter(event.spell, idx);
            if (expIdx >= 0) {
                event.setCanceled(true); // Never launch target/block for Eruption.
                event.context.attachments.put(ERUPTION_PARAMS, new LeadParams(
                        ERUPTION_PARAMS, expIdx, event.spellStats.getAmpMultiplier(), event.spellStats.getAoeMultiplier()));
                return;
            }
        }

        if (effect == EffectHarm.INSTANCE && isQuakeHarm(event.spell, idx)) {
            event.setCanceled(true); // Never apply Ars Harm for Quaking.
            castQuaking(level, owner, event, idx);
            return;
        }

        if (effect == EffectKnockback.INSTANCE) {
            int snareIdx = clapSnareAfter(event.spell, idx);
            if (snareIdx >= 0) {
                event.setCanceled(true); // Never knock back self for Temblor Clap.
                event.context.attachments.put(CLAP_PARAMS, new LeadParams(
                        CLAP_PARAMS, snareIdx, event.spellStats.getAmpMultiplier(), event.spellStats.getAoeMultiplier()));
                return;
            }
        }

        if (effect == EffectSnare.INSTANCE && isClapSnare(event.spell, idx)) {
            event.setCanceled(true); // Never snare self for Temblor Clap.
            castTemblorClap(level, owner, event, idx);
            return;
        }

        if (effect == EffectExplosion.INSTANCE && isEruptionExplosion(event.spell, idx)) {
            event.setCanceled(true); // Never explode directly for Eruption.
            castEruption(level, owner, event, idx);
        }
    }

    // --- Spell Implementations ---

    private static void castBarricade(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event) {
        HitAttachment impact = event.context.getAttachment(BARRICADE_IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult || !owner.isAlive() || owner.serverLevel() != level) return;
        SpellStats stats = event.spellStats;
        int potency = Math.max(0, (int) Math.round(stats.getAmpMultiplier()));
        int duration = Math.max(0, (int) Math.round(stats.getDurationMultiplier()));
        boolean crouching = event.context.tag.getBoolean(CROUCH);
        EntityType<? extends AbstractMonolith> wallType = ModEntityType.TOTEMIC_WALL.get();

        if (impact.hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity target) {
            if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, target.blockPosition())) return;
            if (crouching) {
                if (level.random.nextFloat() <= 0.05F) {
                    WandUtil.summonQuadOffensiveTrap(owner, target, ModEntityType.TOTEMIC_BOMB.get(), potency);
                } else {
                    int xShift = level.random.nextInt(-1, 1);
                    int zShift = level.random.nextInt(-1, 1);
                    WandUtil.summonMonolith(owner, target, ModEntityType.TOTEMIC_BOMB.get(), xShift, zShift, potency);
                }
            } else {
                int roll = level.random.nextInt(3);
                if (roll == 0) {
                    int[] rowToRemove = Util.getRandom(WandUtil.CONFIG_1_ROWS, owner.getRandom());
                    Direction dir = Direction.fromYRot(target.getYHeadRot());
                    switch (dir) {
                        case NORTH -> rowToRemove = WandUtil.CONFIG_1_NORTH_ROW;
                        case SOUTH -> rowToRemove = WandUtil.CONFIG_1_SOUTH_ROW;
                        case WEST -> rowToRemove = WandUtil.CONFIG_1_WEST_ROW;
                        case EAST -> rowToRemove = WandUtil.CONFIG_1_EAST_ROW;
                        default -> {}
                    }
                    WandUtil.summonSquareTrap(owner, target, wallType, rowToRemove, duration);
                } else if (roll == 1) {
                    WandUtil.summonWallTrap(owner, target, wallType, duration);
                } else {
                    WandUtil.summonRandomPillarsTrap(owner, target, wallType, duration);
                }
            }
        } else if (impact.hit instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bh.getBlockPos();
            if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, pos)) return;
            if (crouching) {
                if (level.random.nextFloat() <= 0.05F) {
                    WandUtil.summonQuadOffensiveTrap(owner, pos, ModEntityType.TOTEMIC_BOMB.get(), potency);
                } else {
                    WandUtil.summonMonolith(owner, pos, ModEntityType.TOTEMIC_BOMB.get(), 0, 0, potency);
                }
            } else {
                WandUtil.summonWallTrap(owner, pos, wallType, duration);
            }
        }
    }

    private static void castQuaking(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        LeadParams params = event.context.getAttachment(QUAKE_PARAMS);
        event.context.attachments.remove(QUAKE_PARAMS);
        if (params == null || params.payloadIndex != idx || !owner.isAlive() || owner.serverLevel() != level) return;

        SpellStats stats = event.spellStats;
        float baseDamage = SpellConfig.QuakingDamage.get().floatValue() * WandUtil.damageMultiply();
        float damage = Math.max(1.0F, baseDamage + (float) (params.amp + stats.getAmpMultiplier()));
        boolean crouching = event.context.tag.getBoolean(CROUCH);
        int extraReach = Math.max(0, (int) Math.round(params.aoe + Math.max(0.0D, stats.getDurationMultiplier())));
        int maxStep = crouching ? Mth.clamp(4 + extraReach, 2, 10) : Mth.clamp(12 + extraReach * 2, 4, 24);

        ModSpells.QUAKING.playSound(level, owner, ModSounds.RUMBLE.get());
        EventQueue.getServerInstance().addEvent(new QuakeWave(level, owner, crouching, maxStep, damage));
    }

    private static void castTemblorClap(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        LeadParams params = event.context.getAttachment(CLAP_PARAMS);
        event.context.attachments.remove(CLAP_PARAMS);
        if (params == null || params.payloadIndex != idx || !owner.isAlive() || owner.serverLevel() != level
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner) return;

        double radius = Math.max(1.5D, ModSpells.TEMBLOR_CLAP.defaultStats().getRadius()
                + (owner.onGround() ? 0.5D : 0.0D) + params.aoe);
        float mult = WandUtil.damageMultiply();
        float minDmg = SpellConfig.TemblorClapDamage.get().floatValue() * mult;
        float maxDmg = SpellConfig.TemblorClapMaxDamage.get().floatValue() * mult;
        float rolled = Mth.clamp(minDmg + RandomUtil.nextInt(level.random, Math.max(1, (int) (maxDmg - minDmg))), minDmg, maxDmg);
        float damage = Math.max(1.0F, rolled + (float) params.amp);
        int stunSeconds = Math.max(1, (int) Math.round(3.0D + EffectSnare.INSTANCE.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier()));
        int stunTicks = MathHelper.secondsToTicks(stunSeconds);

        double groundY = BlockFinder.findGroundY(level, owner.position());
        BlockPos groundPos = BlockPos.containing(owner.position().x, groundY - 1.0D, owner.position().z);
        int color = level.hasChunkAt(groundPos) && !level.getBlockState(groundPos).isAir()
                ? level.getBlockState(groundPos).getMapColor(level, groundPos).col
                : 0xfefaa3;
        level.sendParticles(new SmashParticleOption(new ColorUtil(color), (float) radius, 10),
                owner.getX(), owner.getY() + 0.5F, owner.getZ(), 0, 0, 0, 0, 0);

        new SpellExplosion(level, owner, owner.damageSources().mobAttack(owner), owner.blockPosition(), (float) radius, damage) {
            @Override
            public void explodeHurt(Entity target, DamageSource damageSource, double x, double y, double z, double seen, float actualDamage) {
                if (target instanceof LivingEntity living && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(living)) {
                    super.explodeHurt(target, damageSource, x, y, z, seen, actualDamage);
                    living.addEffect(new MobEffectInstance(GoetyEffects.STUNNED.get(), stunTicks));
                }
            }
        };
        ModSpells.TEMBLOR_CLAP.playSound(level, owner, ModSounds.REDSTONE_EXPLODE.get(), 2.0F, 1.0F);
    }

    private static void castEruption(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        LeadParams params = event.context.getAttachment(ERUPTION_PARAMS);
        event.context.attachments.remove(ERUPTION_PARAMS);
        HitAttachment impact = event.context.getAttachment(ERUPTION_IMPACT);
        if (params == null || params.payloadIndex != idx || impact == null || impact.hit != event.rayTraceResult
                || !owner.isAlive() || owner.serverLevel() != level) return;

        BlockPos pos;
        if (impact.hit instanceof EntityHitResult eh) pos = eh.getEntity().blockPosition();
        else if (impact.hit instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) pos = bh.getBlockPos().above();
        else return;
        if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, pos)) return;

        Volcano volcano = ModEntityType.VOLCANO.get().create(level);
        if (volcano == null) return;
        int potency = Math.max(0, (int) Math.round(params.amp + event.spellStats.getAmpMultiplier()));
        float extraPower = (float) ((params.aoe + event.spellStats.getAoeMultiplier()) * 0.5D);
        volcano.setTrueOwner(owner);
        volcano.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        ForgeEventFactory.onFinalizeSpawn(volcano, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
        volcano.setExplosionPower(Math.max(1.0F, volcano.getExplosionPower() + extraPower));
        volcano.setLifeSpan(6);
        volcano.setPotency(potency);
        volcano.setUpgraded(SpellConfig.PyroclastStun.get());
        level.addFreshEntity(volcano);
    }

    // --- Timed Quake Wave (bounded & void-safe) ---

    private static final class QuakeWave implements ITimedEvent {
        private final WeakReference<ServerPlayer> ownerRef;
        private final ResourceKey<Level> dimension;
        private final Vec3 origin;
        private final double minY;
        private final float headYaw;
        private final float bodyYaw;
        private final boolean surround;
        private final int maxStep;
        private final float damage;
        private int step = 0;

        QuakeWave(ServerLevel level, ServerPlayer owner, boolean surround, int maxStep, float damage) {
            this.ownerRef = new WeakReference<>(owner);
            this.dimension = level.dimension();
            this.origin = owner.position();
            this.minY = owner.getBoundingBox().minY;
            this.headYaw = owner.yHeadRot;
            this.bodyYaw = owner.yBodyRot;
            this.surround = surround;
            this.maxStep = maxStep;
            this.damage = damage;
        }

        @Override
        public void tick(boolean serverSide) {
            ServerPlayer owner = ownerRef.get();
            if (!serverSide || owner == null || !owner.isAlive() || owner.isRemoved()
                    || owner.serverLevel().dimension() != dimension) {
                step = maxStep + 1;
                return;
            }
            ServerLevel level = owner.serverLevel();
            if (step > maxStep) return;
            if (surround) {
                surroundStep(level, owner, step);
            } else {
                lineStep(level, owner, step, 0.0F);
                lineStep(level, owner, step, 1.5F);
                lineStep(level, owner, step, -1.5F);
            }
            step++;
        }

        @Override
        public boolean isExpired() {
            return step > maxStep;
        }

        private void lineStep(ServerLevel level, ServerPlayer owner, int distance, float side) {
            int hitY = Mth.floor(minY - 0.5D);
            double loY = origin.y - 2.0D;
            double hiY = origin.y + 3.0D;
            float rad = headYaw * Mth.DEG_TO_RAD;
            float f = Mth.cos(rad);
            float f1 = Mth.sin(rad);
            double px = origin.x + distance * Mth.sin((float) (Math.PI + rad)) + f * side;
            double pz = origin.z + distance * Mth.cos(rad) + f1 * side;
            BlockPos bp = new BlockPos(Mth.floor(px), hitY, Mth.floor(pz));
            if (!available(level, bp)) return;
            spawnQuakeBlock(level, owner, bp);
            hurtQuakeColumn(level, owner, px, pz, loY, hiY, distance);
            if (distance % 4 == 0 && side == 0.0F) playQuakeSound(level, bp.above());
        }

        private void surroundStep(ServerLevel level, ServerPlayer owner, int distance) {
            if (distance <= 0) return;
            int hitY = Mth.floor(minY - 0.5D);
            double spread = Math.PI * 2.0D;
            int arcLen = Math.max(4, Mth.ceil(distance * spread));
            double loY = origin.y - 1.0D;
            double hiY = origin.y + 3.0D;
            boolean sounded = false;
            for (int i = 0; i < arcLen; i++) {
                double theta = ((double) i / arcLen - 0.5D) * spread;
                double px = origin.x + Math.cos(theta) * distance;
                double pz = origin.z + Math.sin(theta) * distance;
                BlockPos bp = new BlockPos(Mth.floor(px), hitY, Mth.floor(pz));
                if (!available(level, bp)) continue;
                int floorLimit = Math.max(level.getMinBuildHeight(), hitY - 8);
                while (bp.getY() > floorLimit && level.getBlockState(bp).getRenderShape() != RenderShape.MODEL) {
                    bp = bp.below();
                }
                if (level.getBlockState(bp).getRenderShape() == RenderShape.MODEL) {
                    spawnQuakeBlock(level, owner, bp);
                }
                if (!sounded && distance % 4 == 0) {
                    sounded = true;
                    playQuakeSound(level, bp.above());
                }
                hurtQuakeColumn(level, owner, px, pz, loY, hiY, distance);
            }
        }

        private void spawnQuakeBlock(ServerLevel level, ServerPlayer owner, BlockPos bp) {
            BlockState state = level.getBlockState(bp);
            BlockState above = level.getBlockState(bp.above());
            if (!state.is(Blocks.AIR) && !state.hasBlockEntity() && !above.blocksMotion()) {
                ModFallingBlock falling = new ModFallingBlock(level, Vec3.atCenterOf(bp.above()), state,
                        (float) (0.2D + owner.getRandom().nextGaussian() * 0.15D));
                level.addFreshEntity(falling);
            }
        }

        private void hurtQuakeColumn(ServerLevel level, ServerPlayer owner, double px, double pz, double loY, double hiY, int distance) {
            AABB box = new AABB(px - 0.5D, loY, pz - 0.5D, px + 0.5D, hiY, pz + 0.5D);
            List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, box);
            for (LivingEntity target : entities) {
                if (target != owner && target.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(target)
                        && !MobUtil.areAllies(target, owner)) {
                    if (target.hurt(owner.damageSources().mobAttack(owner), damage)) {
                        MobUtil.push(target, 0.0D, 0.1D * distance + owner.getRandom().nextDouble() * 0.15D, 0.0D);
                    }
                }
            }
        }

        private void playQuakeSound(ServerLevel level, BlockPos pos) {
            float pitch = 0.8F + level.random.nextFloat() * 0.4F;
            level.playSound(null, pos, ModSounds.WALL_ERUPT.get(), SoundSource.PLAYERS, 1.0F, pitch);
            level.playSound(null, pos, ModSounds.DIRT_DEBRIS.get(), SoundSource.PLAYERS, 1.0F, pitch);
            level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, pitch);
        }

        private static boolean available(ServerLevel level, BlockPos pos) {
            return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
        }
    }
}
