package com.mint.goetyoutlands.client.renderer.shadow;

import com.mint.goetyoutlands.goety_outlands;
import com.mint.goetyoutlands.common.shadow.ShadowEmergence;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.slf4j.Logger;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class ServantShadowRenderer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<Draw> pending = new ArrayList<>();
    private static final Set<EntityType<?>> failedTypes = new HashSet<>();
    private static boolean collecting;
    private static LivingEntity drawing;
    private static RenderTarget capture;
    private static ShadowBuffers buffers;
    private static ShaderInstance composite;

    private record Draw(LivingEntity appearance, double x, double y, double z, float yaw, int light, ShadowEmergence gate) {}

    private ServantShadowRenderer() {}

    /**
     * Submit a visible appearance for this frame from a world entity renderer (or AFTER_ENTITIES).
     * Coordinates are interpolated world coordinates, not relative to the camera. The caller owns
     * the appearance and its animation state; this pass never spawns, ticks or moves that entity.
     */
    public static void submit(LivingEntity appearance, double x, double y, double z, float yaw, int packedLight) {
        RenderSystem.assertOnRenderThread();
        if (collecting && !failedTypes.contains(appearance.getType())) {
            pending.add(new Draw(appearance, x, y, z, yaw, packedLight, null));
        }
    }

    static void submitGate(ShadowEmergence gate, int light) {
        if (collecting) pending.add(new Draw(gate.preview(), gate.getX(), gate.getY(), gate.getZ(), gate.getYRot(), light, gate));
    }

    @SubscribeEvent
    public static void renderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            pending.clear();
            collecting = true;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            collecting = false;
            try {
                if (!pending.isEmpty() && composite != null) drawPass(event);
            } finally {
                pending.clear(); // Never retain display entities or their level between frames.
            }
        }
    }

    private static void drawPass(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget world = mc.getMainRenderTarget();
        ShaderInstance previous = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0), depthTexture = RenderSystem.getShaderTexture(1);
        float[] oldColor = RenderSystem.getShaderColor();
        float red = oldColor[0], green = oldColor[1], blue = oldColor[2], alpha = oldColor[3];
        try {
            if (capture == null || capture.isStencilEnabled() != world.isStencilEnabled()) {
                if (capture != null) capture.destroyBuffers();
                capture = new TextureTarget(world.width, world.height, true, Minecraft.ON_OSX);
                if (world.isStencilEnabled()) capture.enableStencil();
                capture.setClearColor(0, 0, 0, 0);
            } else if (capture.width != world.width || capture.height != world.height) {
                capture.resize(world.width, world.height, Minecraft.ON_OSX);
            }
            if (buffers == null) buffers = new ShadowBuffers();
            Vec3 camera = event.getCamera().getPosition();
            boolean hasGate = false;
            for (Draw draw : pending) if (draw.gate != null) { hasGate = true; break; }
            if (!hasGate) {
                beginCapture(world);
                for (Draw draw : pending) drawAppearance(mc, draw, camera, event.getPoseStack(), event.getPartialTick(), 0);
                world.bindWrite(true);
                composite(null, 0);
            } else {
                // Different feet may be on different surfaces. Clip only the corresponding capture.
                pending.sort((a, b) -> Double.compare(camera.distanceToSqr(b.x,b.y,b.z), camera.distanceToSqr(a.x,a.y,a.z)));
                Matrix4f inverse = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix())
                        .mul(event.getPoseStack().last().pose()).invert();
                for (Draw draw : pending) {
                    ShadowEmergence gate = draw.gate;
                    float elapsed = gate == null ? 0 : gate.age(event.getPartialTick());
                    float phase = gate == null ? 0 : gate.modelPhase(elapsed);
                    int frame = gate == null ? 0 : gate.atlasFrame(elapsed);
                    if (gate != null) {
                        world.bindWrite(true);
                        ShadowEmergeRenderer.plane(event, gate, 0, frame);
                        ShadowEmergeRenderer.plane(event, gate, 1, frame);
                    }
                    if (draw.appearance != null && (gate == null || phase > 6)) {
                        beginCapture(world);
                        drawAppearance(mc, draw, camera, event.getPoseStack(), event.getPartialTick(),
                                gate == null ? 0 : ShadowEmergeRenderer.offset(gate, phase));
                        world.bindWrite(true);
                        composite(gate != null && phase < ShadowEmergence.SURFACE ? inverse : null, (float)(draw.y-camera.y));
                    }
                    if (gate != null) ShadowEmergeRenderer.plane(event, gate, 2, frame);
                }
            }
        } finally {
            world.bindWrite(true);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShaderTexture(1, depthTexture);
            RenderSystem.setShaderColor(red, green, blue, alpha);
            RenderSystem.setShader(() -> previous);
        }
    }

    private static void beginCapture(RenderTarget world) {
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull();
        RenderSystem.colorMask(true, true, true, true); RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.defaultBlendFunc(); RenderSystem.disableBlend();
        capture.clear(Minecraft.ON_OSX);
        capture.copyDepthFrom(world); // Includes solid terrain and opaque entities, never changes their depth.
        capture.bindWrite(true);
        buffers.begin(capture);
    }

    private static void drawAppearance(Minecraft mc, Draw draw, Vec3 camera, PoseStack view, float partialTick, float heightOffset) {
        if (draw.appearance.level() != mc.level || failedTypes.contains(draw.appearance.getType())) return;
        drawing = draw.appearance;
        try {
            EntityRenderer<? super LivingEntity> renderer = mc.getEntityRenderDispatcher().getRenderer(drawing);
            Vec3 offset = renderer.getRenderOffset(drawing, partialTick);
            PoseStack pose = new PoseStack();
            pose.last().pose().set(view.last().pose());
            pose.last().normal().set(view.last().normal());
            pose.translate(draw.x - camera.x + offset.x, draw.y - camera.y + offset.y + heightOffset, draw.z - camera.z + offset.z);
            // Use the actual renderer (including GeckoLib and equipment layers), not a model cast.
            // Bypass dispatcher extras such as ground shadows, hitboxes and fire quads.
            renderer.render(drawing, draw.yaw, partialTick, pose, buffers, draw.light);
        } catch (RuntimeException ex) {
            failedTypes.add(drawing.getType());
            LOGGER.warn("Skipping shadow for {} until reload or disconnect", drawing.getType(), ex);
        } finally {
            drawing = null;
            buffers.finish();
        }
    }

    private static void composite(Matrix4f inverse, float y) {
        // Transform the horizontal world plane into clip space, using the depth of the actual
        // model/gear instead of cutting a horizontal stripe out of the screen-space silhouette.
        var plane = composite.safeGetUniform("GroundPlane");
        if (inverse == null) plane.set(0, 0, 0, 1F);
        else plane.set(inverse.m01()-y*inverse.m03(), inverse.m11()-y*inverse.m13(),
                inverse.m21()-y*inverse.m23(), inverse.m31()-y*inverse.m33());
        RenderSystem.setShaderTexture(1, capture.getDepthTextureId());
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> composite);
        RenderSystem.setShaderTexture(0, capture.getColorTextureId());
        BufferBuilder triangle = Tesselator.getInstance().getBuilder();
        triangle.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
        triangle.vertex(-1, -1, 0).endVertex();
        triangle.vertex(3, -1, 0).endVertex();
        triangle.vertex(-1, 3, 0).endVertex();
        BufferUploader.drawWithShader(triangle.end());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hideCopyName(RenderNameTagEvent event) {
        if (event.getEntity() == drawing) event.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        collecting = false;
        pending.clear();
        failedTypes.clear();
        if (buffers != null) buffers.reset();
        if (capture != null) {
            capture.destroyBuffers();
            capture = null;
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    @Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws IOException {
            ShadowEmergeRenderer.reload(event.getResourceProvider());
            var id = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "servant_shadow");
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION), shader -> {
                composite = shader;
                failedTypes.clear();
                if (buffers != null) buffers.reset();
            });
        }
    }
}
