package com.mint.goetyoutlands.client.model;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class TenShadowsClothMotion {
    // Models are shared by all wearers; spring history is not. Neither keys nor values keep a level alive.
    private static final Cache<LivingEntity, Motion> MOTION = CacheBuilder.newBuilder().weakKeys().maximumSize(256).build();
    private static final Motion REST = new Motion();

    private final ModelPart cape, hem, tabard, leftFront, rightFront, leftSide, rightSide;

    public TenShadowsClothMotion(ModelPart body) {
        cape = body.getChild("cape");
        hem = cape.getChild("cape_lower");
        tabard = body.getChild("front_tabard");
        ModelPart skirt = body.getChild("shadow_skirt");
        // The exported _r panels sit at positive model X (the wearer's left).
        leftFront = skirt.getChild("skirt_front_r");
        rightFront = skirt.getChild("skirt_front_l");
        leftSide = skirt.getChild("skirt_side_r");
        rightSide = skirt.getChild("skirt_side_l");
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity wearer = event.getEntity();
        if (!wearer.level().isClientSide || !wearer.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.TEN_SHADOWS_CHESTPLATE.get())) return;

        Motion motion = MOTION.getIfPresent(wearer);
        if (motion != null && motion.tick == wearer.tickCount) return;
        double x = wearer.getX(), y = wearer.getY(), z = wearer.getZ();
        float yaw = wearer.yBodyRot;
        double dx, dy, dz;
        if (motion != null && motion.tick + 1 == wearer.tickCount) {
            dx = x - motion.x;
            dy = y - motion.y;
            dz = z - motion.z;
        } else {
            dx = dy = dz = 0;
            motion = null;
        }
        if (motion == null || dx * dx + dy * dy + dz * dz > 16.0) {
            // Equip, missed ticks or teleport: don't turn the discontinuity into an impulse.
            motion = new Motion();
            MOTION.put(wearer, motion);
        } else {
            float sin = Mth.sin(yaw * Mth.DEG_TO_RAD), cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
            motion.step((float) (dz * cos - dx * sin), (float) (dx * cos + dz * sin),
                    (float) dy, Mth.wrapDegrees(yaw - motion.yaw) * Mth.DEG_TO_RAD);
        }
        motion.x = x;
        motion.y = y;
        motion.z = z;
        motion.yaw = yaw;
        motion.tick = wearer.tickCount;
    }

    public void pose(LivingEntity wearer, HumanoidModel<?> original, float partialTick) {
        Motion m = MOTION.getIfPresent(wearer);
        if (m == null || m.tick != wearer.tickCount) m = REST;
        float lift = Mth.clamp(m.lift.at(partialTick), -0.11F, 1.04F);
        float sway = Mth.clamp(m.sway.at(partialTick), -0.55F, 0.55F);
        rotate(cape, lift, sway * 0.4F, sway);
        // The tip spring is in shoulder space; the lower hinge already inherits the upper rotation.
        float bend = Mth.clamp(m.tipLift.at(partialTick) - lift, -0.32F, 0.52F);
        float twist = Mth.clamp(m.tipSway.at(partialTick) - sway, -0.36F, 0.36F);
        rotate(hem, bend, twist * 0.4F, twist);

        float billow = Mth.clamp(m.billow.at(partialTick), -0.06F, 0.42F);
        float drift = Mth.clamp(m.drift.at(partialTick), -0.38F, 0.38F);
        // Use the posed thighs rather than synthesizing a second walk cycle. This also covers crouching and riding.
        float left = original.leftLeg.xRot - original.body.xRot;
        float right = original.rightLeg.xRot - original.body.xRot;
        front(leftFront, left, billow, drift);
        front(rightFront, right, billow, drift);
        front(tabard, Math.min(left, right), billow * 1.2F, drift * 1.3F);
        side(leftSide, left, billow, drift, 1);
        side(rightSide, right, billow, drift, -1);
    }

    private static void front(ModelPart panel, float thigh, float billow, float drift) {
        float stride = Math.max(0, -thigh);
        float lift = Math.max(billow + stride * 0.55F, stride - 0.17F);
        rotate(panel, -Mth.clamp(lift, -0.06F, 1.35F), drift * 0.45F, drift * 0.5F);
    }

    private static void side(ModelPart panel, float thigh, float billow, float drift, int sign) {
        float flare = Math.max(0, -sign * drift) + Math.abs(thigh) * 0.09F + Math.max(0, billow) * 0.3F;
        rotate(panel, Mth.clamp(thigh * 0.32F - billow * 0.25F, -0.55F, 0.45F),
                drift * 0.6F, -sign * Math.min(flare, 0.4F));
    }

    private static void rotate(ModelPart part, float pitch, float yaw, float roll) {
        PartPose rest = part.getInitialPose();
        part.xRot = rest.xRot + pitch;
        part.yRot = rest.yRot + yaw;
        part.zRot = rest.zRot + roll;
    }

    private static final class Motion {
        final Spring lift = new Spring(), tipLift = new Spring(), sway = new Spring(), tipSway = new Spring();
        final Spring billow = new Spring(), drift = new Spring();
        double x, y, z;
        float yaw;
        int tick;

        void step(float forward, float lateral, float vertical, float turn) {
            lift.step(Mth.clamp(forward * 2.35F + Math.abs(lateral) * 0.5F - vertical * 0.9F, -0.09F, 0.9F), 0.23F, 0.58F);
            sway.step(Mth.clamp(lateral * 1.5F + turn * 0.65F, -0.5F, 0.5F), 0.26F, 0.57F);
            tipLift.step(lift.angle * 1.25F, 0.16F, 0.65F);
            tipSway.step(sway.angle * 1.2F, 0.16F, 0.65F);
            billow.step(Mth.clamp(Math.abs(forward) * 0.35F + Math.abs(lateral) * 0.65F - vertical * 0.62F, -0.05F, 0.38F), 0.17F, 0.62F);
            drift.step(Mth.clamp(lateral * 0.95F - turn * 0.52F, -0.35F, 0.35F), 0.19F, 0.60F);
        }
    }

    private static final class Spring {
        float previous, angle, velocity;

        void step(float target, float stiffness, float damping) {
            previous = angle;
            velocity = velocity * damping + (target - angle) * stiffness;
            angle += velocity;
        }

        float at(float partialTick) { return Mth.lerp(partialTick, previous, angle); }
    }
}
