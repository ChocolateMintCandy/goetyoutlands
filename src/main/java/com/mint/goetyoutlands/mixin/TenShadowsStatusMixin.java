package com.mint.goetyoutlands.mixin;

import com.mint.goetyoutlands.common.shadow.TenShadowsEnvironment;
import com.mint.goetyoutlands.common.shadow.TenShadowsStatusResponses;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Common vanilla entry points in the configured mappings; no client-only classes or global changes to potion ticking. */
@Mixin(LivingEntity.class)
abstract class TenShadowsStatusMixin {
    @ModifyVariable(method = {"addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z", "m_147207_(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            "forceAddEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)V", "m_147215_(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)V"}, at = @At("HEAD"), argsOnly = true, require = 2, allow = 2, remap = false)
    private MobEffectInstance outlands$incoming(MobEffectInstance instance) {
        return (Object)this instanceof ServerPlayer player ? TenShadowsStatusResponses.incoming(player, instance) : instance;
    }

    // The unique .05D here is the levitation target velocity per amplifier; leave gravity, friction and jumps alone.
    @ModifyConstant(method = {"travel(Lnet/minecraft/world/phys/Vec3;)V", "m_7023_(Lnet/minecraft/world/phys/Vec3;)V"}, constant = @Constant(doubleValue = .05D), require = 1, allow = 1, remap = false)
    private double outlands$lift(double speed) {
        return (Object)this instanceof Player player ? TenShadowsEnvironment.lift(player, speed) : speed;
    }

    @Mixin(MobEffectInstance.class)
    static abstract class Hidden implements TenShadowsStatusResponses.Tail {
        @Shadow(aliases = "f_19510_", remap = false) @Nullable private MobEffectInstance hiddenEffect;
        @Override @Nullable public MobEffectInstance outlands$hiddenEffect() { return hiddenEffect; }
    }
}
