package com.mint.goetyoutlands.common.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import static com.mint.goetyoutlands.common.entity.OutlandsChimera.Action.*;

/** Owns locomotion only while the chassis is folded and combat has no target. */
final class OutlandsChimeraPatrolGoal extends Goal {
    private final OutlandsChimera mob;
    private Path path;
    private Vec3 destination;
    private float bearing;
    private long nextSearch;

    OutlandsChimeraPatrolGoal(OutlandsChimera mob){
        this.mob=mob;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean requiresUpdateEveryTick(){return true;}
    @Override public boolean canUse(){
        long now=mob.level().getGameTime();
        if(now<nextSearch || mob.action()!=IDLE || mob.getTarget()!=null || !mob.onGround() || mob.isInWater())return false;
        nextSearch=now+20+mob.getRandom().nextInt(21);
        Vec3 point=LandRandomPos.getPos(mob,12,3);
        if(point==null || mob.distanceToSqr(point)<16)return false;
        Path candidate=mob.getNavigation().createPath(point.x,point.y,point.z,0);
        if(candidate==null || !candidate.canReach() || candidate.isDone())return false;
        path=candidate;destination=point;
        bearing=OutlandsChimera.bearing(point.subtract(mob.position()));
        return true;
    }
    @Override public boolean canContinueToUse(){
        return path!=null && mob.getTarget()==null && !mob.isInWater()
                && (mob.action()==TURN || mob.action().gait());
    }
    @Override public void start(){mob.begin(TURN);}
    @Override public void tick(){
        if(mob.getTarget()!=null || path==null)return;
        if(mob.action()==TURN){
            mob.chassis(Mth.approachDegrees(mob.body(),bearing,1.5625f));
            if(Math.abs(Mth.wrapDegrees(bearing-mob.body()))<=3){
                if(mob.getNavigation().moveTo(path,0))mob.advanceWalk(false);else path=null;
            }
        }else{
            var a=mob.action();
            if(a.stoppingWalk() || mob.getNavigation().isDone() || a.walking() && destination.subtract(mob.position()).horizontalDistanceSqr()<1){
                if(!mob.settlingWalk()){mob.getNavigation().stop();mob.begin(IDLE);path=null;}
            }else mob.advanceWalk(false);
            if(path!=null)mob.getNavigation().setSpeedModifier(.75*OutlandsChimera.gaitSpeed(mob.action(),mob.age(0)));
        }
        mob.aim(mob.body(),0);
    }
    @Override public void stop(){
        path=null;
        nextSearch=mob.level().getGameTime()+40+mob.getRandom().nextInt(61);
        // Combat takes over the existing gait and either redirects the path or decelerates along it.
        if(mob.action().gait() && mob.enemy(mob.getTarget()) && !mob.isInWater())return;
        mob.getNavigation().stop();
        if(mob.action()==TURN || mob.action().gait() && !mob.action().deployed)mob.begin(IDLE);
    }
}
