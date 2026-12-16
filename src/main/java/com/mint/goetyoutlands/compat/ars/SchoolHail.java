package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.HailCloud;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectConjureWater;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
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

import java.util.Set;

public final class SchoolHail {
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "hail_impact");
    private static final String AFTER_WATER = goety_outlands.MOD_ID + ":hail_after_water";
    private static final Set<AbstractAugment> ALLOWED = Set.of(
            AugmentAOE.INSTANCE, AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolHail() {}

    private static boolean matchesFreeze(Spell spell, int index) {
        return GoetySchoolGlyphs.markedSchoolAt(spell, index, EffectFreeze.INSTANCE, GoetySchoolGlyphs.FROST, ALLOWED);
    }

    private record Impact(HitResult hit, Vec3 feet) implements IContextAttachment {
        @Override public ResourceLocation id() { return IMPACT; }
    }

    // Keep augmented water/terrain spells native. A Delay can change the time, not the pairing or the impact column.
    private static int payload(Spell spell, int water) {
        if (water < 0 || water >= spell.recipe.size() || spell.recipe.get(water) != EffectConjureWater.INSTANCE) return -1;
        int i = water + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return matchesFreeze(spell, i) ? i : -1;
    }

    private static boolean hasPair(Spell spell, int start) {
        for (int i = start; i < spell.recipe.size(); i++) {
            if (payload(spell, i) >= 0) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberHit(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner) || !EffectConjureWater.INSTANCE.isEnabled()) return;
        int start = GoetySchoolGlyphs.frostProjectileStart(resolver.spell);
        if (start < 0 || !hasPair(resolver.spell, start)) return;
        HitResult hit = event.getHitResult();
        Vec3 feet;
        if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity living) feet = living.position();
        else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) feet = Vec3.atBottomCenterOf(bh.getBlockPos());
        else return;
        shot.spellResolver = resolver.clone();
        var context = shot.spellResolver.spellContext;
        context.delay(null);
        context.tag.remove(AFTER_WATER);
        context.attachments.put(IMPACT, new Impact(hit, feet));
    }

    private static boolean mayWater(ServerLevel level, ServerPlayer owner, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        return !level.dimensionType().ultraWarm() && GoetySchoolGlyphs.frostMayAffect(level, owner, pos)
                && GoetySchoolGlyphs.frostMayAffect(level, owner, pos.relative(hit.getDirection()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if ((event.resolveEffect != EffectConjureWater.INSTANCE && event.resolveEffect != EffectFreeze.INSTANCE)
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        int i = event.context.getCurrentIndex() - 1;
        if (event.resolveEffect == EffectConjureWater.INSTANCE) {
            if (payload(event.spell, i) < 0) return;
            event.context.tag.remove(AFTER_WATER);
            // Ars checks the struck position, but it can write water into the adjacent position instead.
            if (impact.hit instanceof BlockHitResult bh && !mayWater(level, owner, bh)) event.setCanceled(true);
            return;
        }
        if (!matchesFreeze(event.spell, i)) return;
        int lead = i - 1;
        while (lead > 0 && (event.spell.recipe.get(lead) instanceof AbstractAugment || event.spell.recipe.get(lead) == EffectDelay.INSTANCE)) lead--;
        if (payload(event.spell, lead) != i) return;
        event.setCanceled(true); // A refused water stage cannot create either a cloud or an unprotected terrain freeze.
        if (!event.context.tag.contains(AFTER_WATER) || event.context.tag.getInt(AFTER_WATER) != i) return;
        event.context.tag.remove(AFTER_WATER);
        if (!owner.isAlive() || owner.serverLevel() != level) return;
        if (impact.hit instanceof BlockHitResult bh && !mayWater(level, owner, bh)) return;
        spawn(level, owner, impact, event.spellStats);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterWater(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectConjureWater.INSTANCE || !(event.world instanceof ServerLevel level)
                || event.context.getPreviousContext() != null) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        int next = payload(event.spell, event.context.getCurrentIndex() - 1);
        if (next < 0) return;
        if (impact.hit instanceof BlockHitResult bh) {
            BlockPos pos = bh.getBlockPos(), adjacent = pos.relative(bh.getDirection());
            if (!level.hasChunkAt(pos) || !level.hasChunkAt(adjacent)
                    || (!level.getFluidState(pos).is(FluidTags.WATER) && !level.getFluidState(adjacent).is(FluidTags.WATER))) return;
        }
        event.context.tag.putInt(AFTER_WATER, next);
    }

    private static void spawn(ServerLevel level, ServerPlayer owner, Impact impact, SpellStats stats) {
        Vec3 feet = impact.feet;
        BlockPos pos = BlockPos.containing(feet);
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isInWorldBounds(pos)) return;
        HailCloud cloud = new HailCloud(level, owner, null);
        if (impact.hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity victim) {
            // Ordinary Hail climbs up to four blocks above the original target, but its cloud does not follow it.
            while (pos.getY() < feet.y + 4 && level.isInWorldBounds(pos) && !level.getBlockState(pos).blocksMotion()) pos = pos.above();
            cloud.setTarget(victim);
        } else pos = pos.above(4);
        if (!level.isInWorldBounds(pos)) return;
        var spell = ModSpells.HAIL;
        var base = spell.defaultStats();
        cloud.setRadius((float) Mth.clamp(base.getRadius() + stats.getAoeMultiplier(), 1.0, 12.0));
        cloud.setLifeSpan(Mth.clamp(base.getDuration() + (int) Math.round(base.getDuration() * stats.getDurationMultiplier()), 20, 600));
        float baseDamage = SpellConfig.HailDamage.get().floatValue() * WandUtil.damageMultiply();
        cloud.setExtraDamage(Math.max(-baseDamage + 0.5F, (float) stats.getAmpMultiplier()));
        cloud.setPos(feet.x, pos.getY(), feet.z);
        if (level.addFreshEntity(cloud)) spell.playSound(level, owner, SoundEvents.PLAYER_HURT_FREEZE);
    }
}
