package com.mint.goetyoutlands.mixin;

import com.mint.goetyoutlands.common.shadow.ShadowLineage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerLevel.class)
abstract class ShadowSummonSourceMixin {
    // Goety can assign the player as owner of a servant's summons. Scope only the actual native call
    // (not also its passengers), so nested calls and exceptions restore the correct emitter in finally.
    @Redirect(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void outlands$tick(Entity actor) { ShadowLineage.tick(actor, false); }

    @Redirect(method = "tickPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"))
    private void outlands$ride(Entity actor) { ShadowLineage.tick(actor, true); }
}
