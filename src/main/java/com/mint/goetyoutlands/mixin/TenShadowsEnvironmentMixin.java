package com.mint.goetyoutlands.mixin;

import com.mint.goetyoutlands.common.shadow.TenShadowsEnvironment;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Vanilla/Forge in the configured mappings: after Player's flying exemption, before storing the next movement multiplier. */
@Mixin(Entity.class)
abstract class TenShadowsEnvironmentMixin {
    @ModifyVariable(method = {"makeStuckInBlock", "m_7601_"}, at = @At("HEAD"), argsOnly = true, remap = false)
    private Vec3 outlands$terrain(Vec3 speed, BlockState state, Vec3 original) {
        return (Object)this instanceof Player player ? TenShadowsEnvironment.drag(player, state, speed) : speed;
    }

    @ModifyVariable(method = {"setTicksFrozen(I)V", "m_146917_(I)V"}, at = @At("HEAD"), argsOnly = true, remap = false)
    private int outlands$freeze(int ticks) {
        return (Object)this instanceof ServerPlayer player ? TenShadowsEnvironment.freeze(player, ticks) : ticks;
    }
}
