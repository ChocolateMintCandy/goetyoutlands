package com.mint.goetyoutlands.mixin.client;

import com.mint.goetyoutlands.client.renderer.shadow.ServantShadowRenderer;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class ShadowWorldRenderMixin {
    // Vanilla world draws only. RenderLivingEvent does not include arbitrary add-on renderers.
    // Named / Forge runtime aliases verified against the configured mappings; recheck on MC upgrades.
    @Inject(method = {"renderEntity", "m_109517_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void outlands$drawProjection(Entity e, double camX, double camY, double camZ, float pt,
                                        PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        if (!(e instanceof LivingEntity living) || !MainShadows.isProjection(e)) return;
        ServantShadowRenderer.submit(living, Mth.lerp(pt, e.xOld, e.getX()), Mth.lerp(pt, e.yOld, e.getY()),
                Mth.lerp(pt, e.zOld, e.getZ()), Mth.rotLerp(pt, e.yRotO, e.getYRot()),
                Minecraft.getInstance().getEntityRenderDispatcher().getPackedLightCoords(e, pt));
        ci.cancel();
    }
}
