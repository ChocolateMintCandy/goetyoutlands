package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.util.SpellUtil;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCrush;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class SchoolPulverize {
    private static final Set<AbstractAugment> ALLOWED = Set.of(AugmentAOE.INSTANCE, AugmentPierce.INSTANCE);

    private SchoolPulverize() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveCrush(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectCrush.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !(event.rayTraceResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK
                || event.spell.getCastMethod() != MethodTouch.INSTANCE || !MethodTouch.INSTANCE.isEnabled()
                || event.spell.recipe.size() < 2 || event.spell.recipe.get(1) instanceof AbstractAugment
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.markedSchoolAt(event.spell, event.context.getCurrentIndex() - 1,
                        EffectCrush.INSTANCE, GoetySchoolGlyphs.GEOMANCY, ALLOWED)
                || !(ModSpells.PULVERIZE instanceof PulverizeSpell spell)) return;
        BlockPos pos = hit.getBlockPos();
        if (!owner.isAlive() || owner.serverLevel() != level || !owner.mayBuild() || !GoetySchoolGlyphs.mayAffectBlock(level, owner, pos)) {
            event.setCanceled(true);
            return;
        }
        // Decide using the blocks that are there when the effect runs, not the ones that started a Delay.
        var stats = event.spellStats;
        List<BlockPos> candidates = SpellUtil.calcAOEBlocks(owner, pos, hit, stats.getAoeMultiplier(), stats.getBuffCount(AugmentPierce.INSTANCE));
        List<BlockPos> valid = new ArrayList<>();
        var baseStats = spell.defaultStats();
        var face = hit.getDirection();
        for (BlockPos target : candidates) {
            if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, target)) continue;
            var state = level.getBlockState(target);
            if (state.hasBlockEntity() || state.getDestroySpeed(level, target) < 0) continue;
            if (spell.rightBlock(level, owner, target, face, baseStats)) valid.add(target);
        }
        if (valid.isEmpty()) return;
        event.setCanceled(true);
        for (BlockPos target : valid) {
            spell.pulverize(level, owner, target); // One host recipe per block, including its drops. Never invoke the staff's area branch.
        }
    }
}
