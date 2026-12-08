package com.mint.goetyoutlands.client.renderer.shadow;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mint.goetyoutlands.common.shadow.ShadowEmergence;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@OnlyIn(Dist.CLIENT)
public final class ShadowEmergeRenderer extends EntityRenderer<ShadowEmergence> {
    private static final String DIR = "effects/shadow_emerge/";
    private static final ResourceLocation GROUND = id("textures/effect/shadow_emerge/ground_shadow.png");
    private static Layout layout;

    public ShadowEmergeRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(ShadowEmergence entity) { return GROUND; }
    @Override public void render(ShadowEmergence gate, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = gate.age(pt);
        if (layout != null && age >= 0 && age < gate.duration()) ServantShadowRenderer.submitGate(gate, light);
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, path); }
    private record Layer(ResourceLocation texture, float originX, float originY) {}
    private record Layout(int cols, int rows, Layer[] layers, float groundW, float groundD, float uprightW, float uprightH,
                          float back, float front, float baseline, float[] times, float[] offsets) {}

    static void reload(ResourceProvider resources) {
        try (var a = resources.openAsReader(id(DIR + "timing.json")); var b = resources.openAsReader(id(DIR + "preview_layout.json"))) {
            JsonObject timing = GsonHelper.parse(a), sizes = GsonHelper.parse(b);
            int cols = timing.get("columns").getAsInt(), rows = timing.get("rows").getAsInt();
            if (cols * rows != ShadowEmergence.DURATION || timing.get("frame_count").getAsInt() != cols * rows
                    || timing.get("ticks_per_frame").getAsInt() != 1 || timing.get("loop").getAsBoolean()) throw new IOException("Invalid emergence clock");
            JsonArray sequence = timing.getAsJsonArray("layers"), frame = timing.getAsJsonArray("frame_size");
            Layer[] layers = new Layer[3];
            for (int i = 0; i < layers.length; i++) {
                JsonObject item = sequence.get(i).getAsJsonObject();
                JsonArray origin = item.getAsJsonArray("origin_px");
                layers[i] = new Layer(id("textures/effect/shadow_emerge/" + item.get("texture").getAsString()),
                        f(origin, 0) / f(frame, 0), f(origin, 1) / f(frame, 1));
            }
            JsonArray ground = sizes.getAsJsonArray("ground_plane_size_xz"), upright = sizes.getAsJsonArray("upright_plane_size_wh");
            JsonObject depth = sizes.getAsJsonObject("relative_to_viewer_positive_toward_camera"), curve = sizes.getAsJsonObject("appearance_y_offset");
            JsonArray ticks = curve.getAsJsonArray("ticks"), values = curve.getAsJsonArray("values");
            float[] times = new float[ticks.size()], offsets = new float[ticks.size()];
            if (times.length < 2 || values.size() != times.length) throw new IOException("Invalid emergence curve");
            for (int i = 0; i < times.length; i++) {
                times[i] = f(ticks, i); offsets[i] = f(values, i);
                if (i > 0 && times[i] <= times[i - 1]) throw new IOException("Unordered emergence keys");
            }
            layout = new Layout(cols, rows, layers, f(ground, 0), f(ground, 1), f(upright, 0), f(upright, 1),
                    depth.get("back_wisps").getAsFloat(), depth.get("front_wisps").getAsFloat(),
                    sizes.get("upright_baseline_y_above_ground").getAsFloat(), times, offsets);
        } catch (IOException | RuntimeException ex) {
            layout = null;
            LogUtils.getLogger().warn("Invalid shadow emergence resources; skipping the entrance until reload", ex);
        }
    }
    private static float f(JsonArray array, int i) { return array.get(i).getAsFloat(); }
    private static float scaleY(ShadowEmergence gate) { return gate.figureHeight() / 1.95F; }
    static float offset(ShadowEmergence gate, float age) {
        float[] t = layout.times, v = layout.offsets;
        for (int i = 1; i < t.length; i++) {
            if (age > t[i]) continue;
            float u = Mth.clamp((age - t[i-1]) / (t[i] - t[i-1]), 0, 1);
            return scaleY(gate) * Mth.lerp(u*u*(3-2*u), v[i-1], v[i]);
        }
        return scaleY(gate) * v[v.length-1];
    }

    static void plane(RenderLevelStageEvent event, ShadowEmergence gate, int layerIndex, int frame) {
        if (layout == null || frame <= 0 || frame >= ShadowEmergence.DURATION - 1) return;
        Layer layer = layout.layers[layerIndex];
        float sy = scaleY(gate), sx = Math.max(sy, (gate.figureWidth() + 1.74F * sy) / 2.34F);
        float u = (frame % layout.cols) / (float)layout.cols, v = (frame / layout.cols) / (float)layout.rows;
        float u1 = u + 1F/layout.cols, v1 = v + 1F/layout.rows;
        Vec3 camera = event.getCamera().getPosition();
        float x = (float)(gate.getX()-camera.x), y = (float)(gate.getY()-camera.y), z = (float)(gate.getZ()-camera.z);
        Matrix4f matrix = event.getPoseStack().last().pose();
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableCull();
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, layer.texture);
        Minecraft.getInstance().getTextureManager().getTexture(layer.texture).setFilter(false, false);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        if (layerIndex == 0) {
            float w = layout.groundW*sx, d = layout.groundD*sx, x0 = x-w*layer.originX, z0 = z-d*layer.originY;
            y += 0.006F;
            buf.vertex(matrix,x0,y,z0).uv(u,v).endVertex(); buf.vertex(matrix,x0+w,y,z0).uv(u1,v).endVertex();
            buf.vertex(matrix,x0+w,y,z0+d).uv(u1,v1).endVertex(); buf.vertex(matrix,x0,y,z0+d).uv(u,v1).endVertex();
        } else {
            float dist = Mth.sqrt(x*x+z*z), nx = dist < 0.0001F ? 0 : -x/dist, nz = dist < 0.0001F ? 1 : -z/dist;
            float depth = sx*(layerIndex == 1 ? layout.back : layout.front);
            x += nx*depth; z += nz*depth;
            float w = layout.uprightW*sx, h = layout.uprightH*sy;
            float lo = -w*layer.originX, hi = lo+w, top = y+layout.baseline+h*layer.originY, bot = top-h;
            buf.vertex(matrix,x+nz*lo,top,z-nx*lo).uv(u,v).endVertex(); buf.vertex(matrix,x+nz*hi,top,z-nx*hi).uv(u1,v).endVertex();
            buf.vertex(matrix,x+nz*hi,bot,z-nx*hi).uv(u1,v1).endVertex(); buf.vertex(matrix,x+nz*lo,bot,z-nx*lo).uv(u,v1).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
    }
}
