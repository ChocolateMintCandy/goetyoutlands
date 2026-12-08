package com.mint.goetyoutlands.mixin;

import com.mint.goetyoutlands.common.shadow.TenShadowsCountermeasures;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.ProtectionEnchantment;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Two native paths not covered by a cancellable Forge ignition/knockback event in the configured mappings. */
@Mixin(Entity.class)
abstract class TenShadowsIgnitionMixin {
    // All normal ignition sources converge here. Preserve negative contact cooldowns, extinguishing and direct lava damage.
    @ModifyVariable(method = {"setRemainingFireTicks(I)V", "m_7311_(I)V"}, at = @At("HEAD"), argsOnly = true, remap = false)
    private int outlands$stopIgnition(int ticks) {
        return ticks > 0 && (Object)this instanceof ServerPlayer player && TenShadowsCountermeasures.stopsIgnition(player) ? 0 : ticks;
    }

    @Mixin(Explosion.class)
    static abstract class BlastImpulse {
        // Forge Detonate is BEFORE exposure and damage: being on its entity list does not prove there was a push.
        // Target only the actual explosion call, not every mod that asks vanilla for a blast-protection quote.
        @Group(name = "outlandsBlastImpulse", min = 1, max = 1)
        @Redirect(method = {"explode", "m_46061_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/ProtectionEnchantment;getExplosionKnockbackAfterDampener(Lnet/minecraft/world/entity/LivingEntity;D)D"), require = 0, remap = false)
        private double outlands$blastNamed(LivingEntity target, double strength) { return outlands$impulse(target, strength); }

        @Group(name = "outlandsBlastImpulse", min = 1, max = 1)
        @Redirect(method = {"explode", "m_46061_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/ProtectionEnchantment;m_45135_(Lnet/minecraft/world/entity/LivingEntity;D)D"), require = 0, remap = false)
        private double outlands$blastRuntime(LivingEntity target, double strength) { return outlands$impulse(target, strength); }

        private static double outlands$impulse(LivingEntity target, double strength) {
            double vanilla = ProtectionEnchantment.getExplosionKnockbackAfterDampener(target, strength);
            return target instanceof ServerPlayer player ? TenShadowsCountermeasures.blast(player, vanilla) : vanilla;
        }
    }
}
