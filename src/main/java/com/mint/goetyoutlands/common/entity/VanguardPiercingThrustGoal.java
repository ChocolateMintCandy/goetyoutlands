package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.utils.MobUtil;
import com.mint.goetyoutlands.compat.ars.RunicVanguardArsMagic;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

final class VanguardPiercingThrustGoal extends Goal {
    private static final double RANGE = 8.0;
    private static final int RECOVERY_END = 20;
    private final RunicVanguardServant mob;

    VanguardPiercingThrustGoal(RunicVanguardServant mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean freeToAttack() {
        return mob.isAlive() && !mob.isMeleeAttacking() && !mob.isStaying() && !mob.isCommanded() && !mob.isPassenger();
    }

    private boolean enemy(LivingEntity e) {
        return e != mob && e.isAlive() && e.isPickable() && !e.isInvulnerable() && !mob.isAlliedTo(e) && !e.isAlliedTo(mob)
                && MobUtil.canAttack(mob, e) && MobUtil.ownedCanAttack(mob, e);
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !mob.thrustReady() || !freeToAttack()) return false;
        double d = mob.distanceToSqr(target);
        return d >= 16 && d <= RANGE * RANGE && enemy(target) && (!mob.isGuardingArea() || mob.isWithinGuard(target.blockPosition()))
                && mob.hasLineOfSight(target);
    }

    @Override
    public void start() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        mob.getNavigation().stop();
        Vec3 origin = mob.position().add(0, mob.getBbHeight() * 0.62, 0);
        mob.beginThrust(origin, target.getBoundingBox().getCenter().subtract(origin).normalize());
    }

    @Override
    public boolean canContinueToUse() {
        var thrust = mob.getThrust();
        return thrust != null && freeToAttack() && mob.level().getGameTime() - thrust.start() < RECOVERY_END
                && thrust.origin().distanceToSqr(mob.getX(), mob.getY() + mob.getBbHeight() * 0.62, mob.getZ()) <= 1.0;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        if (!canContinueToUse()) { stop(); return; }
        var thrust = mob.getThrust();
        if (thrust.reach() < 0 && mob.level().getGameTime() - thrust.start() == RunicVanguardServant.IMPACT_TICK) strike(thrust);
    }

    private void strike(RunicVanguardServant.Thrust thrust) {
        Vec3 start = thrust.origin(), end = start.add(thrust.direction().scale(RANGE));
        var wall = mob.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        mob.releaseThrust(start.distanceTo(end)); // The renderer uses this same clipped segment even on a miss.
        LivingEntity first = null, second = null;
        double near = Double.POSITIVE_INFINITY, far = Double.POSITIVE_INFINITY;
        for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(0.01), this::enemy)) {
            AABB box = e.getBoundingBox();
            Vec3 hit = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (hit == null) continue;
            double d = start.distanceToSqr(hit);
            if (d < near) { second = first; far = near; first = e; near = d; }
            else if (d < far) { second = e; far = d; }
        }
        float damage = (float)mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean primaryHit = first != null && mob.doHurtTarget(damage, first);
        if (second != null) mob.doHurtTarget(damage * 0.5F, second);
        // Both physical hits use the original ray; an attunement never transfers to the rear target.
        if (primaryHit && first.isAlive() && mob.level() instanceof ServerLevel server) {
            RunicVanguardArsMagic.onThrust(server, mob, first);
        }
    }

    @Override
    public void stop() { mob.endThrust(); }
}
