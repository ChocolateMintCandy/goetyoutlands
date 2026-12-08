package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCrush;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolPulverize {
    private SchoolPulverize() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveCrush(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectCrush.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !(event.rayTraceResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !GoetySchoolGlyphs.geomancyTouch(event, owner)
                || !(ModSpells.PULVERIZE instanceof PulverizeSpell spell)) return;
        BlockPos pos = hit.getBlockPos();
        if (!owner.isAlive() || owner.serverLevel() != level || !owner.mayBuild() || !GoetySchoolGlyphs.mayAffectBlock(level, owner, pos)) {
            event.setCanceled(true);
            return;
        }
        // Decide using the block that is there when the effect runs, not the one that started a Delay.
        if (!spell.rightBlock(level, owner, pos, hit.getDirection(), spell.defaultStats())) return;
        event.setCanceled(true);
        var state = level.getBlockState(pos);
        if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) return;
        spell.pulverize(level, owner, pos); // One host recipe, including its drops. Never invoke the staff's area branch.
    }
}
