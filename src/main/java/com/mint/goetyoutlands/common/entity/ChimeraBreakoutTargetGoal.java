package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.utils.MobUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;

import javax.annotation.Nullable;
import java.util.EnumSet;

/** Borrow the TARGET flag only when the ordinary Goety target is not being reached. */
final class ChimeraBreakoutTargetGoal extends Goal {
    private static final int STALL_TICKS = 20, RANGE = 8;
    private final WildenChimeraServant mob;
    private int primary = -1, blocker = -1, lastProgress, nextScan;
    private float bestDistance;

    ChimeraBreakoutTargetGoal(WildenChimeraServant mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (!mob.mayPursue() || !legal(target) || mob.action() != WildenChimeraServant.Action.IDLE) {
            primary = -1;
            return false;
        }
        float distance = mob.distanceTo(target);
        if (primary != target.getId() || distance < bestDistance - .5F || inReach(target) && mob.hasLineOfSight(target)) {
            primary = target.getId();
            bestDistance = distance;
            lastProgress = mob.tickCount;
            return false;
        }
        if (mob.tickCount - lastProgress < STALL_TICKS || mob.tickCount < nextScan) return false;
        nextScan = mob.tickCount + 10;
        // Measure new progress from here even if a moving target previously passed closer.
        bestDistance = distance;
        LivingEntity owner = mob.getTrueOwner();
        double bestScore = Double.POSITIVE_INFINITY;
        blocker = -1;
        for (LivingEntity near : mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(RANGE))) {
            double d = mob.distanceToSqr(near);
            if (near == target || d > RANGE * RANGE || !legal(near)) continue;
            boolean threat = near instanceof Mob enemy && (enemy.getTarget() == mob || owner != null && enemy.getTarget() == owner)
                    || mob.getLastHurtByMob() == near || owner != null && owner.getLastHurtByMob() == near;
            boolean minion = near instanceof IOwned owned && target.getUUID().equals(owned.getOwnerId());
            if (!threat && !minion && !MobUtil.isOwnedTargetable(mob, near)) continue;
            double score = d + (threat ? 0 : RANGE * RANGE + 1);
            if (score >= bestScore || !mob.hasLineOfSight(near) || !reachable(near)) continue;
            bestScore = score;
            blocker = near.getId();
        }
        return blocker != -1;
    }

    private boolean inReach(LivingEntity enemy) {
        float width = mob.getBbWidth() * 2;
        return mob.distanceToSqr(enemy) <= width * width + enemy.getBbWidth();
    }

    private boolean reachable(LivingEntity enemy) {
        if (inReach(enemy)) return true;
        Path path = mob.getNavigation().createPath(enemy, 1);
        return path != null && path.canReach();
    }

    private boolean legal(@Nullable LivingEntity entity) {
        return entity != null && entity.isAlive() && mob.canAttack(entity)
                && (!mob.isGuardingArea() || mob.isWithinGuard(entity.blockPosition()));
    }

    @Nullable private LivingEntity lookup(int id) {
        return mob.level().getEntity(id) instanceof LivingEntity living ? living : null;
    }

    @Override public void start() { mob.setTarget(lookup(blocker)); }

    @Override public boolean canContinueToUse() {
        LivingEntity near = mob.getTarget();
        if (!mob.mayPursue() || !legal(near) || near.getId() != blocker) return false;
        // Do not abort a committed attack merely because its target stepped outside the search radius.
        if (mob.action() != WildenChimeraServant.Action.IDLE) return true;
        if (mob.distanceToSqr(near) > RANGE * RANGE || !mob.hasLineOfSight(near)) return false;
        if (mob.tickCount < nextScan) return true;
        nextScan = mob.tickCount + 10;
        return reachable(near);
    }

    @Override public void stop() {
        LivingEntity current = mob.getTarget(), original = lookup(primary);
        // A new explicit order or a different Goety target wins over our remembered one.
        if (current == null || current.getId() == blocker) mob.setTarget(legal(original) ? original : null);
        primary = blocker = -1;
    }
}
