package com.mint.goetyoutlands.client.renderer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** Client tick positions and time-stamped poses of one wearer. Contains no world or entity reference. */
final class TenShadowsAfterimageHistory {
    private static final int SIZE = 16, MASK = SIZE - 1;
    private static final double MAX_STEP_SQR = 4.0;
    private final Vector3d[] feet = new Vector3d[SIZE];
    private final Pose[] poses = new Pose[SIZE];
    private int tick = -1, firstTick, lastPoseTick = -1, newest, count;
    int idleStart;
    boolean hasMoved;

    TenShadowsAfterimageHistory(int jointCount) {
        for (int i = 0; i < SIZE; i++) {
            feet[i] = new Vector3d();
            poses[i] = new Pose(jointCount);
        }
    }

    void step(AbstractClientPlayer p) {
        int t = p.tickCount;
        double d2 = distanceToLast(p);
        if (tick < 0 || t != tick + 1 || d2 > MAX_STEP_SQR) {
            firstTick = idleStart = t;
            count = 0;
            lastPoseTick = -1;
            hasMoved = false;
        } else if (d2 > 0.000025) {
            idleStart = t;
            hasMoved = true;
        }
        feet[t & MASK].set(p.getX(), p.getY(), p.getZ());
        tick = t;
    }

    boolean continuous(AbstractClientPlayer p) {
        return tick == p.tickCount && distanceToLast(p) <= MAX_STEP_SQR;
    }

    private double distanceToLast(AbstractClientPlayer p) {
        return feet[tick & MASK].distanceSquared(p.getX(), p.getY(), p.getZ());
    }

    boolean feetAt(double time, Vector3d out) {
        int lo = Mth.floor(time);
        if (lo < firstTick || lo <= tick - SIZE || time > tick) return false;
        Vector3d a = feet[lo & MASK];
        if (lo == tick) out.set(a);
        else a.lerp(feet[(lo + 1) & MASK], time - lo, out);
        return true;
    }

    void capture(AbstractClientPlayer p, float partial, Matrix4f root, Vec3 camera, ModelPart[] parts) {
        // One slot per rendered tick, not per frame. Rendering faster never shortens the trail.
        if (lastPoseTick != tick) {
            newest = (newest + 1) & MASK;
            count = Math.min(count + 1, SIZE);
            lastPoseTick = tick;
        }
        Pose pose = poses[newest];
        pose.time = (double) tick - 1 + partial;
        // Keep only the offset from the feet in the matrix (crouch, swimming, model scale, etc.).
        pose.offset.set(root.m30() - (Mth.lerp(partial, p.xOld, p.getX()) - camera.x),
                root.m31() - (Mth.lerp(partial, p.yOld, p.getY()) - camera.y),
                root.m32() - (Mth.lerp(partial, p.zOld, p.getZ()) - camera.z));
        root.getUnnormalizedRotation(pose.rotation).normalize();
        root.getScale(pose.scale);
        pose.read(parts);
    }

    Pose latest(double time) {
        return count != 0 && Math.abs(time - poses[newest].time) <= 2 ? poses[newest] : null;
    }

    boolean poseAt(double time, Pose out) {
        Pose hi = null;
        for (int i = 0; i < count; i++) {
            Pose lo = poses[(newest - i) & MASK];
            if (lo.time <= time) {
                if (time == lo.time) out.mix(lo, lo, 0);
                else if (hi == null || hi.time - lo.time > 4) return false;
                else out.mix(lo, hi, (float)((time - lo.time) / (hi.time - lo.time)));
                return true;
            }
            hi = lo;
        }
        return false; // Never invent past steps on equip, teleport or first tracking.
    }

    static final class Pose {
        final Vector3d offset = new Vector3d();
        final Quaternionf rotation = new Quaternionf();
        final Vector3f scale = new Vector3f();
        final float[] joints;
        double time;

        Pose(int jointCount) { joints = new float[9 * jointCount]; }

        void read(ModelPart[] parts) {
            int i = 0;
            for (ModelPart p : parts) {
                joints[i++] = p.x; joints[i++] = p.y; joints[i++] = p.z;
                joints[i++] = p.xRot; joints[i++] = p.yRot; joints[i++] = p.zRot;
                joints[i++] = p.xScale; joints[i++] = p.yScale; joints[i++] = p.zScale;
            }
        }

        void apply(ModelPart[] parts) {
            int i = 0;
            for (ModelPart p : parts) {
                p.setPos(joints[i], joints[i + 1], joints[i + 2]);
                p.setRotation(joints[i + 3], joints[i + 4], joints[i + 5]);
                p.xScale = joints[i + 6]; p.yScale = joints[i + 7]; p.zScale = joints[i + 8];
                i += 9;
            }
        }

        private void mix(Pose a, Pose b, float f) {
            a.offset.lerp(b.offset, f, offset);
            a.scale.lerp(b.scale, f, scale);
            a.rotation.slerp(b.rotation, f, rotation);
            for (int i = 0; i < joints.length; i++) {
                int field = i % 9;
                float x = a.joints[i], y = b.joints[i];
                joints[i] = field >= 3 && field < 6
                        ? x + f * Mth.wrapDegrees((y - x) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD
                        : Mth.lerp(f, x, y);
            }
            time = Mth.lerp(f, a.time, b.time);
        }
    }
}
