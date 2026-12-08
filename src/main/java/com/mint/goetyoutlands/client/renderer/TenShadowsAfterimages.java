package com.mint.goetyoutlands.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mint.goetyoutlands.common.shadow.ShadowBinding;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.EnumMap;

@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class TenShadowsAfterimages {
    private static final RenderType SHADOW = RenderType.entityNoOutline(ResourceLocation.fromNamespaceAndPath(
            goety_outlands.MOD_ID, "textures/models/armor/ten_shadows_afterimage.png"));
    private static final Cache<AbstractClientPlayer, TenShadowsAfterimageHistory> HISTORY =
            CacheBuilder.newBuilder().weakKeys().maximumSize(128).build();
    private static Rig worn, echo;
    private static TenShadowsAfterimageHistory.Pose blend;
    private static MultiBufferSource.BufferSource buffer;
    private static PoseStack levelStack;
    private static final PoseStack view = new PoseStack();
    private static final Matrix4f inverseView = new Matrix4f(), root = new Matrix4f();
    private static final Vector3d feet = new Vector3d(), current = new Vector3d();
    private static final Vector3f left = new Vector3f();
    private static Vec3 camera = Vec3.ZERO;

    private TenShadowsAfterimages() {}

    static void bake(EnumMap<EquipmentSlot, HumanoidModel<?>> live, EnumMap<EquipmentSlot, HumanoidModel<?>> copies) {
        worn = new Rig(live);
        echo = new Rig(copies);
        blend = new TenShadowsAfterimageHistory.Pose(echo.joints.length);
        HISTORY.invalidateAll();
    }

    public static void addPlayerLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Recorder(renderer));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof AbstractClientPlayer p) || worn == null) return;
        TenShadowsAfterimageHistory h = HISTORY.getIfPresent(p);
        if (!ShadowBinding.available(p)) {
            if (h != null) HISTORY.invalidate(p);
            return;
        }
        if (h == null) {
            h = new TenShadowsAfterimageHistory(worn.joints.length);
            HISTORY.put(p, h);
        }
        h.step(p);
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent e) {
        if (e.getEntity() instanceof AbstractClientPlayer p) HISTORY.invalidate(p);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        HISTORY.invalidateAll();
        levelStack = null;
    }

    @SubscribeEvent
    public static void stage(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            // Only the world player pass: exclude hotbar hands, inventory dolls and other offscreen draws.
            levelStack = e.getPoseStack();
            view.last().pose().set(levelStack.last().pose());
            view.last().normal().set(levelStack.last().normal());
            view.last().pose().invert(inverseView);
            camera = e.getCamera().getPosition();
            left.set(e.getCamera().getLeftVector());
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) levelStack = null;
    }

    private static final class Recorder extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Recorder(PlayerRenderer renderer) { super(renderer); }

        @Override
        public void render(PoseStack stack, MultiBufferSource ignored, int light, AbstractClientPlayer p,
                           float step, float speed, float pt, float age, float yaw, float pitch) {
            if (stack != levelStack || !ShadowBinding.available(p)) return;
            TenShadowsAfterimageHistory h = HISTORY.getIfPresent(p);
            if (h != null && h.continuous(p)) {
                // The real armor layer already posed the joints and both cloth hinges. Strip the old camera.
                inverseView.mul(stack.last().pose(), root);
                h.capture(p, pt, root, camera, worn.joints);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void beforePlayer(RenderPlayerEvent.Pre e) {
        if (levelStack != e.getPoseStack() || !(e.getEntity() instanceof AbstractClientPlayer p)) return;
        TenShadowsAfterimageHistory h = HISTORY.getIfPresent(p);
        if (h == null) return;
        if (!ShadowBinding.available(p) || !h.continuous(p)) {
            HISTORY.invalidate(p);
            return;
        }
        double time = (double)p.tickCount - 1 + e.getPartialTick();
        if (!h.feetAt(time, current)) return;
        int light = e.getPackedLight();
        if (h.hasMoved && time - h.idleStart < 8) {
            // Far to near: fill the original trail without extending it past the last seven ticks.
            for (int delay = 7; delay >= 3; delay--) {
                float near = (7 - delay) / 4.0F;
                trail(h, time, delay, Mth.lerp(near, .17F, .36F), Mth.lerp(near, .10F, .05F), light);
            }
        } else {
            double phase = (time - h.idleStart) % 128;
            float pulse = pulse(phase, 11, 10) + pulse(phase, 44, 8) + pulse(phase, 79, 12);
            TenShadowsAfterimageHistory.Pose last = h.latest(time);
            if (pulse > 0.001F && last != null) {
                draw(last, current, pulse * .25F, pulse * .43F, true, light);
                draw(last, current, pulse * .49F, pulse * .20F, true, light);
            }
        }
    }

    private static float pulse(double phase, int start, int length) {
        if (phase <= start || phase >= start + length) return 0;
        float s = Mth.sin((float)((phase - start) * Math.PI / length));
        return s * s;
    }

    private static void trail(TenShadowsAfterimageHistory h, double time, int delay, float opacity, float side, int light) {
        if (!h.feetAt(time - delay, feet) || !h.poseAt(time - delay, blend)) return;
        float separation = (float)Math.min(1, current.distance(feet) / .12);
        if (separation > .01F) draw(blend, feet, opacity * separation, side * separation, false, light);
    }

    private static void draw(TenShadowsAfterimageHistory.Pose pose, Vector3d pos, float alpha, float side,
                             boolean split, int light) {
        if (buffer == null) buffer = MultiBufferSource.immediate(new BufferBuilder(65536));
        pose.apply(echo.joints);
        VertexConsumer vertices = buffer.getBuffer(SHADOW);
        for (int group = 0; group < (split ? 4 : 1); group++) {
            float x = side * (group == 1 ? .69F : group == 2 ? .93F : group == 3 ? .43F : 1F);
            view.pushPose();
            try {
                view.translate(pos.x - camera.x + pose.offset.x + left.x * x, pos.y - camera.y + pose.offset.y,
                        pos.z - camera.z + pose.offset.z + left.z * x);
                view.mulPose(pose.rotation);
                view.scale(pose.scale.x, pose.scale.y, pose.scale.z);
                echo.render(view, vertices, light, alpha, split ? group : -1);
            } finally { view.popPose(); }
        }
        // Private, color-only translucent batch. Terrain occludes it; it cannot occlude or tint the real armor.
        buffer.endBatch(SHADOW);
    }

    private static final class Rig {
        final ModelPart head, body, armL, armR, legL, legR, bootL, bootR, cape, tabard, skirt;
        final ModelPart[] joints;

        Rig(EnumMap<EquipmentSlot, HumanoidModel<?>> pieces) {
            head = pieces.get(EquipmentSlot.HEAD).head;
            HumanoidModel<?> chest = pieces.get(EquipmentSlot.CHEST);
            body = chest.body; armL = chest.leftArm; armR = chest.rightArm;
            HumanoidModel<?> pants = pieces.get(EquipmentSlot.LEGS), boots = pieces.get(EquipmentSlot.FEET);
            legL = pants.leftLeg; legR = pants.rightLeg; bootL = boots.leftLeg; bootR = boots.rightLeg;
            cape = body.getChild("cape"); tabard = body.getChild("front_tabard"); skirt = body.getChild("shadow_skirt");
            ModelPart mount = head.getChild("adaptation_wheel_mount");
            joints = new ModelPart[]{head, body, armL, armR, legL, legR, bootL, bootR, cape,
                    cape.getChild("cape_lower"), tabard, skirt.getChild("skirt_front_r"), skirt.getChild("skirt_front_l"),
                    skirt.getChild("skirt_side_r"), skirt.getChild("skirt_side_l"), mount, mount.getChild("adaptation_wheel")};
        }

        void render(PoseStack stack, VertexConsumer out, int light, float alpha, int group) {
            if (group < 0 || group == 0) part(head, stack, out, light, alpha); // wheel is a child, not another image
            if (group < 0 || group == 1) {
                cape.visible = tabard.visible = skirt.visible = group < 0;
                try { part(body, stack, out, light, alpha); }
                finally { cape.visible = tabard.visible = skirt.visible = true; }
                part(armL, stack, out, light, alpha); part(armR, stack, out, light, alpha);
            }
            if (group == 2) {
                body.translateAndRotate(stack);
                part(cape, stack, out, light, alpha); part(tabard, stack, out, light, alpha); part(skirt, stack, out, light, alpha);
            }
            if (group < 0 || group == 3) {
                part(legL, stack, out, light, alpha); part(legR, stack, out, light, alpha);
                part(bootL, stack, out, light, alpha); part(bootR, stack, out, light, alpha);
            }
        }

        private static void part(ModelPart part, PoseStack stack, VertexConsumer out, int light, float alpha) {
            part.render(stack, out, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, alpha);
        }
    }
}
