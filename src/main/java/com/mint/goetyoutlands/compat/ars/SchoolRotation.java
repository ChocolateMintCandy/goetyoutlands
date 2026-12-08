package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.geomancy.RotationSpell;
import com.Polarice3.Goety.init.ModSounds;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRotate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolRotation {
    private SchoolRotation() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveRotate(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectRotate.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !(event.rayTraceResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !GoetySchoolGlyphs.geomancyTouch(event, owner)) return;
        event.setCanceled(true); // In particular, do not rotate a refused chest with the native Ars fallback.
        BlockPos pos = hit.getBlockPos();
        if (!owner.isAlive() || owner.serverLevel() != level || !owner.mayBuild() || !GoetySchoolGlyphs.mayAffectBlock(level, owner, pos)) return;
        var state = level.getBlockState(pos);
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) return;
        // Despite its name this host method writes the state. Call once, only after permission is established.
        if (RotationSpell.blockCanRotate(level, pos, hit.getDirection())) {
            level.playSound(null, pos, ModSounds.TOCK.get(), ModSpells.ROTATION.getSoundSource(), 1.0F, 1.0F);
        }
    }
}
