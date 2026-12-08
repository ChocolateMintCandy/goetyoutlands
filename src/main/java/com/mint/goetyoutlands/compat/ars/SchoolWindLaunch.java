package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.init.ModSounds;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolWindLaunch {
    private SchoolWindLaunch() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveLaunch(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectLaunch.INSTANCE || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !MethodSelf.INSTANCE.isEnabled() || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !(event.rayTraceResult instanceof EntityHitResult hit)
                || hit.getEntity() != owner || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.singleSchoolEffect(event, GoetySchoolGlyphs.WIND)
                || event.spell.recipe.get(1) instanceof AbstractAugment) return;
        event.setCanceled(true);
        if (!owner.isAlive() || owner.serverLevel() != level) return;
        // Ordinary Launch replaces velocity. Neither the book's cast-time heading nor an offhand staff sets its power.
        owner.setOnGround(false);
        owner.setDeltaMovement(owner.getLookAngle());
        owner.hurtMarked = true;
        owner.hasImpulse = true;
        owner.resetFallDistance();
        ModSpells.LAUNCH.playSound(level, owner, ModSounds.WIND.get(), 2.0F, 1.0F);
    }
}
