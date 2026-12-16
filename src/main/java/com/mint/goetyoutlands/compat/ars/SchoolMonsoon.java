package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.projectiles.MonsoonCloud;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.util.SpellUtil;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectBurst;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectConjureWater;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLightning;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SchoolMonsoon {
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "monsoon_impact");
    private static final ResourceLocation BEFORE = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "monsoon_before_water");
    private static final String READY = goety_outlands.MOD_ID + ":monsoon_after_water";
    private static final String WATER_AOE = goety_outlands.MOD_ID + ":monsoon_water_aoe";
    private static final Set<AbstractAugment> LIGHTNING_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolMonsoon() {}

    private record Impact(HitResult hit, BlockPos anchor, Vec3 cloud, boolean allowedAtHit, boolean cloudAllowedAtHit) implements IContextAttachment {
        @Override public ResourceLocation id() { return IMPACT; }
    }

    private record WaterBefore(Set<Long> sources, List<BlockPos> targets, Direction face, double aoe) implements IContextAttachment {
        @Override public ResourceLocation id() { return BEFORE; }
    }

    private static boolean matchesLightning(Spell spell, int index) {
        return GoetySchoolGlyphs.markedSchoolAt(spell, index, EffectLightning.INSTANCE, GoetySchoolGlyphs.STORM, LIGHTNING_ALLOWED);
    }

    private static int lightningAfter(Spell spell, int water) {
        if (water < 1 || spell.recipe.get(water) != EffectConjureWater.INSTANCE) return -1;
        int i = water + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (!aug.isEnabled() || aug != AugmentAOE.INSTANCE) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return matchesLightning(spell, i) ? i : -1;
    }

    private static boolean isPairedLightning(Spell spell, int lightning) {
        int i = lightning - 1;
        while (i > 0 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return lightningAfter(spell, i) == lightning;
    }

    private static boolean mayUseColumn(ServerLevel level, ServerPlayer owner, HitResult hit, BlockPos anchor) {
        if (!owner.isAlive() || owner.serverLevel() != level || !owner.mayBuild() || !GoetySchoolGlyphs.mayAffectBlock(level, owner, anchor)) return false;
        return !(hit instanceof BlockHitResult bh) || (!level.dimensionType().ultraWarm()
                && GoetySchoolGlyphs.mayAffectBlock(level, owner, anchor.relative(bh.getDirection())));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberHit(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.level() instanceof ServerLevel level)
                || !(shot.getOwner() instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)
                || !EffectConjureWater.INSTANCE.isEnabled()) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.STORM);
        if (first < 0) return;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            var part = resolver.spell.recipe.get(i);
            if ((part == EffectBurst.INSTANCE || part == EffectLinger.INSTANCE) && part.isEnabled()) return;
            if (lightningAfter(resolver.spell, i) < 0) continue;
            HitResult hit = event.getHitResult();
            Vec3 feet;
            if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity living) feet = living.position();
            else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) feet = Vec3.atBottomCenterOf(bh.getBlockPos());
            else return;
            BlockPos anchor = BlockPos.containing(feet), pos = anchor;
            boolean allowed = mayUseColumn(level, owner, hit, anchor);
            if (hit instanceof BlockHitResult) pos = anchor.above(4);
            else if (allowed) {
                while (pos.getY() < feet.y + 4 && level.isInWorldBounds(pos) && !level.getBlockState(pos).blocksMotion()) pos = pos.above();
            }
            // Different Split hits must own their water stage, Delay queue and original recipient.
            shot.spellResolver = resolver.clone();
            var context = shot.spellResolver.spellContext;
            context.delay(null);
            context.tag.remove(READY);
            context.tag.remove(WATER_AOE);
            context.attachments.remove(BEFORE);
            context.attachments.put(IMPACT, new Impact(hit, anchor, new Vec3(feet.x, pos.getY(), feet.z), allowed,
                    allowed && GoetySchoolGlyphs.mayAffectBlock(level, owner, pos)));
            return;
        }
    }

    private static boolean allowedWater(EffectResolveEvent event) {
        var stats = event.spellStats;
        for (AbstractAugment aug : stats.getAugments()) {
            if (aug != AugmentAOE.INSTANCE) return false;
        }
        return !stats.isSensitive() && stats.getDurationMultiplier() == 0 && stats.getBuffCount(AugmentPierce.INSTANCE) == 0;
    }

    private static boolean isWaterSource(ServerLevel level, BlockPos pos) {
        var fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) && fluid.isSource();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if ((event.resolveEffect != EffectConjureWater.INSTANCE && event.resolveEffect != EffectLightning.INSTANCE)
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        int index = event.context.getCurrentIndex() - 1;
        var tag = event.context.tag;
        if (event.resolveEffect == EffectConjureWater.INSTANCE) {
            if (lightningAfter(event.spell, index) < 0) return;
            tag.remove(READY);
            tag.remove(WATER_AOE);
            event.context.attachments.remove(BEFORE);
            if (!allowedWater(event)) return; // Other equipment/glyph water modifiers keep native Conjure Water.
            double aoe = event.spellStats.getAoeMultiplier();
            if (impact.hit instanceof BlockHitResult bh) {
                Direction face = bh.getDirection();
                List<BlockPos> targets = SpellUtil.calcAOEBlocks(owner, bh.getBlockPos(), bh, aoe, 0);
                if (!impact.allowedAtHit || targets.isEmpty()) {
                    event.setCanceled(true);
                    return;
                }
                for (BlockPos pos : targets) {
                    if (!mayUseColumn(level, owner, bh, pos)) {
                        event.setCanceled(true);
                        return;
                    }
                }
                Set<Long> sources = new HashSet<>();
                for (BlockPos pos : targets) {
                    if (isWaterSource(level, pos)) sources.add(pos.asLong());
                    BlockPos adjacent = pos.relative(face);
                    if (isWaterSource(level, adjacent)) sources.add(adjacent.asLong());
                }
                event.context.attachments.put(BEFORE, new WaterBefore(sources, List.copyOf(targets), face, aoe));
            }
            return;
        }
        if (!matchesLightning(event.spell, index) || !isPairedLightning(event.spell, index)) return;
        int ready = tag.getInt(READY);
        double waterAoe = tag.getDouble(WATER_AOE);
        tag.remove(READY);
        tag.remove(WATER_AOE);
        if (ready == -index) return;
        event.setCanceled(true); // A denied water stage must not fall back to a damaging bolt.
        if (ready != index || !impact.cloudAllowedAtHit || !mayUseColumn(level, owner, impact.hit, impact.anchor)
                || !GoetySchoolGlyphs.mayAffectBlock(level, owner, BlockPos.containing(impact.cloud))) return;
        var spell = ModSpells.MONSOON;
        var base = spell.defaultStats();
        var stats = event.spellStats;
        var cloud = new MonsoonCloud(ModEntityType.MONSOON_CLOUD.get(), level);
        cloud.setOwner(owner);
        cloud.setPos(impact.cloud);
        cloud.setRadius((float) Mth.clamp(base.getRadius() + waterAoe, 1.0, 12.0));
        cloud.setLifeSpan(Mth.clamp(base.getDuration() + (int) Math.round(base.getDuration() * stats.getDurationMultiplier()), 20, 600));
        float baseDamage = SpellConfig.ThunderboltDamage.get().floatValue() * WandUtil.damageMultiply();
        cloud.setExtraDamage(Math.max(-baseDamage + 0.5F, (float) stats.getAmpMultiplier()));
        if (level.addFreshEntity(cloud)) spell.playSound(level, owner, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5F, 1.25F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterWater(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectConjureWater.INSTANCE || !(event.world instanceof ServerLevel level)
                || event.context.getPreviousContext() != null) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        int next = lightningAfter(event.spell, event.context.getCurrentIndex() - 1);
        if (next < 0) return;
        var tag = event.context.tag;
        WaterBefore before = event.context.getAttachment(BEFORE);
        event.context.attachments.remove(BEFORE);
        if (!allowedWater(event)) { tag.putInt(READY, -next); return; }
        double aoe;
        if (impact.hit instanceof BlockHitResult) {
            // A Post on dry blocked faces (or unrelated old water) is not evidence of a water placement.
            if (before == null) return;
            boolean placed = false;
            for (BlockPos pos : before.targets) {
                BlockPos adjacent = pos.relative(before.face);
                if ((level.hasChunkAt(pos) && isWaterSource(level, pos) && !before.sources.contains(pos.asLong()))
                        || (level.hasChunkAt(adjacent) && isWaterSource(level, adjacent) && !before.sources.contains(adjacent.asLong()))) {
                    placed = true;
                    break;
                }
            }
            if (!placed) return;
            aoe = before.aoe;
        } else {
            aoe = event.spellStats.getAoeMultiplier();
        }
        tag.putInt(READY, next);
        tag.putDouble(WATER_AOE, aoe);
    }
}
