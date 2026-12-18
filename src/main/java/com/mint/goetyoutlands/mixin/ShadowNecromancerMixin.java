package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.common.entities.neutral.AbstractNecromancer;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Goety (goety_version_range): necromancers using the shared death path, including soulJar overrides. */
@Mixin(AbstractNecromancer.class)
abstract class ShadowNecromancerMixin {
    // Goety seals the jar before super.die fires the death event. Only die is a mapped Minecraft method.
    @Redirect(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V",
            at = @At(value = "INVOKE", target = "Lcom/Polarice3/Goety/common/entities/neutral/AbstractNecromancer;soulJar()V",
                    remap = false), require = 1, allow = 1)
    private void outlands$sealRealSoul(AbstractNecromancer necromancer) {
        if (!MainShadows.isAnyShadow(necromancer)) necromancer.soulJar();
    }
}
