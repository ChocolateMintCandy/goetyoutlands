package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.util.Cushion;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSlowfall;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolWindCushion {
    private SchoolWindCushion() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveSlowfall(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectSlowfall.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.singleSchoolEffect(event, GoetySchoolGlyphs.WIND)) return;
        var impact = GoetySchoolGlyphs.windHit(event);
        if (impact == null) return;
        event.setCanceled(true);
        if (!impact.mayPlace(level, owner)) return;
        var cushion = new Cushion(ModEntityType.CUSHION.get(), level);
        Vec3 origin = impact.origin();
        cushion.setPos(origin);
        // The host settles even an airborne hit onto the surface below. Check that destination as well.
        var ground = level.clip(new ClipContext(origin, new Vec3(origin.x, level.getMinBuildHeight(), origin.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cushion));
        if (ground.getType() == HitResult.Type.BLOCK && ground.getDirection() == Direction.UP
                && (!GoetySchoolGlyphs.mayAffectBlock(level, owner, ground.getBlockPos())
                || !GoetySchoolGlyphs.mayAffectBlock(level, owner, ground.getBlockPos().above()))) return;
        var base = ModSpells.CUSHION.defaultStats();
        cushion.setRadius((int) base.getRadius());
        cushion.increaseLifeSpan(base.getDuration());
        if (level.addFreshEntity(cushion)) ModSpells.CUSHION.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
    }
}
