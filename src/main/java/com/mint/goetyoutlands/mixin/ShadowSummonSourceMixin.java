package com.mint.goetyoutlands.mixin;

import com.mint.goetyoutlands.common.shadow.ShadowLineage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerLevel.class)
abstract class ShadowSummonSourceMixin {
    // Goety can assign the player as owner of a servant's summons. Scope only the actual native call
    // (not also its passengers), so nested calls and exceptions restore the correct emitter in finally.
    // Each pair must match exactly once in the configured Minecraft named / Forge runtime mappings.
    @Group(name = "outlandsFighterTick", min = 1, max = 1)
    @Redirect(method = {"tickNonPassenger", "m_8647_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"), require = 0, remap = false)
    private void outlands$tickNamed(Entity actor) { ShadowLineage.tick(actor, false); }

    @Group(name = "outlandsFighterTick", min = 1, max = 1)
    @Redirect(method = {"tickNonPassenger", "m_8647_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;m_8119_()V"), require = 0, remap = false)
    private void outlands$tickRuntime(Entity actor) { ShadowLineage.tick(actor, false); }

    @Group(name = "outlandsRiderTick", min = 1, max = 1)
    @Redirect(method = {"tickPassenger", "m_8662_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"), require = 0, remap = false)
    private void outlands$rideNamed(Entity actor) { ShadowLineage.tick(actor, true); }

    @Group(name = "outlandsRiderTick", min = 1, max = 1)
    @Redirect(method = {"tickPassenger", "m_8662_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;m_6083_()V"), require = 0, remap = false)
    private void outlands$rideRuntime(Entity actor) { ShadowLineage.tick(actor, true); }
}
