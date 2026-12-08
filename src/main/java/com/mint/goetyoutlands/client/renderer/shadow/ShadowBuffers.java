package com.mint.goetyoutlands.client.renderer.shadow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
final class ShadowBuffers implements MultiBufferSource {
    private RenderTarget target;
    private final Map<RenderType, RenderType> fixed = new IdentityHashMap<>();
    private final Map<RenderType, RenderType> other = new IdentityHashMap<>();
    private final BufferSource batches;

    ShadowBuffers() {
        Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
        // A foil item writes into the glint and base consumers simultaneously. Keep those buffers
        // distinct, and submit glints after the geometry they depth-test against, as vanilla does.
        for (RenderType type : List.of(Sheets.solidBlockSheet(), Sheets.cutoutBlockSheet(),
                Sheets.translucentCullBlockSheet(), Sheets.bannerSheet(), Sheets.shieldSheet(),
                RenderType.armorGlint(), RenderType.armorEntityGlint(), RenderType.glint(),
                RenderType.glintDirect(), RenderType.glintTranslucent(), RenderType.entityGlint(),
                RenderType.entityGlintDirect())) {
            RenderType layer = redirect(type);
            fixed.put(type, layer);
            builders.put(layer, new BufferBuilder(256));
        }
        batches = MultiBufferSource.immediateWithBuffers(builders, new BufferBuilder(4096));
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        RenderType layer = fixed.get(type);
        if (layer == null) {
            layer = other.get(type);
            if (layer == null) {
                if (other.size() >= 96) other.clear(); // Add-ons can create render types dynamically.
                layer = redirect(type);
                other.put(type, layer);
            }
        }
        return batches.getBuffer(layer);
    }

    void begin(RenderTarget target) {
        this.target = target;
    }

    void finish() {
        batches.endBatch();
    }

    void reset() {
        target = null;
        other.clear();
    }

    private RenderType redirect(RenderType original) {
        // Keep the add-on's shader, texture, vertex format and cutouts. Some layers select a
        // different framebuffer in setup (notably in Fabulous); bind ours *after* their setup.
        return new RenderType("outlands_shadow_layer", original.format(), original.mode(), 256,
                original.affectsCrumbling(), original.mode() == VertexFormat.Mode.QUADS,
                () -> {
                    original.setupRenderState();
                    target.bindWrite(false);
                }, () -> {
                    original.clearRenderState();
                    target.bindWrite(false);
                }) {};
    }
}
