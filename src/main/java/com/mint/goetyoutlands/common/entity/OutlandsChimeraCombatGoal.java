package com.mint.goetyoutlands.common.entity;

import com.mint.goetyoutlands.Register.ModParticles;
import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.common.entity.projectile.OutlandsChimeraEnergyBolt;
import com.mint.goetyoutlands.common.entity.projectile.OutlandsChimeraMissile;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.*;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import static com.mint.goetyoutlands.common.entity.OutlandsChimera.Action.*;

/** The upper weapon and a planted foot commit on separate server clocks; QUAD owns both. */
final class OutlandsChimeraCombatGoal extends Goal {
    static final int ARM_CD=100, QUAD_CD=300, GUN_CD=100, LASER_CD=200, MISSILE_CD=240;
    private static final EntityTypeTest<Entity,LivingEntity> LIVING=EntityTypeTest.forClass(LivingEntity.class);
    private final OutlandsChimera mob;
    private final OutlandsChimeraRig.Pose reference=OutlandsChimeraRig.INSTANCE.new Pose();
    private static final OutlandsChimera.Action[] FOOT_SLAMS={ARM,ARM_FL,ARM_MR,ARM_ML,ARM_BR,ARM_BL};
    static final int SIGHT_GRACE=8;
    private static final int FOOT_CONTACT_TICK=19, SEARCH_MOVE_TICKS=48;
    private static final int SALVO_GROUND_GRACE=12, QUAD_TURN_LIMIT=40;
    private static final double FOOT_START_REACH=3, CHASE_START=48, CHASE_STOP=36;
    private final CombatFootwork footwork=new CombatFootwork();
    private final float quadBias;
    private final Mount energy,laser,gun,returnGun;
    private final IntOpenHashSet pushedThisBurst=new IntOpenHashSet(12);
    private final List<LivingEntity> neighbours=new ArrayList<>(12);
    private final Predicate<LivingEntity> visibleEnemy;
    private LivingEntity locked,tracked;
    private long lostSince=-1,nextCannonScan;
    private int lastSeenId=-1;
    private Vec3 lastSeen;
    private int pursuitId=-1, failedEnergyId=-1, clearEnergyTicks;
    private long lastClearTick=-2, lastQuadTurn=-2, quadTurnStart, quadProgressAt, quadYieldUntil;
    private float bestQuadError;
    private long footStepTick=-2,footRetryAt,footProgressAt;
    private int stepTarget=-1;
    private double footProgressX,footProgressZ;
    private float acquireYaw,acquirePitch,acquireTravel;
    private boolean braced;
    private boolean close,opener,fired;
    private double nearGap;
    private int nextTube,lastGroundTick;
    private Vec3 salvoMark,laserDir;

    OutlandsChimeraCombatGoal(OutlandsChimera mob){
        this.mob=mob;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        visibleEnemy=e->mob.enemy(e) && mob.hasLineOfSight(e);
        quadBias=OutlandsChimera.bearing(reference.sample(QUAD,57,0,0,0).socket("quad_impact"));
        energy=new Mount(ENERGY,7,"muzzle");laser=new Mount(LASER,20,"muzzle");
        // Calibrate each sweep on an actual firing tick, rather than the tilted turret in the deploy clip.
        gun=new Mount(GUN,26,"gun");returnGun=new Mount(GUN,54,"gun");
    }
    @Override public boolean requiresUpdateEveryTick(){return true;}
    @Override public boolean canUse(){return mob.enemy(mob.getTarget());}
    @Override public boolean canContinueToUse(){return canUse() || mob.action().deployed || mob.action().duration>0 || mob.action().walking();}
    @Override public void stop(){
        footwork.trackRange(null);footwork.stop();mob.getNavigation().stop();mob.liftPlant();
        locked=null;tracked=null;braced=false;laserDir=null;close=false;lostSince=-1;nextCannonScan=0;
        lastSeen=null;lastSeenId=pursuitId=failedEnergyId=stepTarget=-1;
        lastQuadTurn=footStepTick=-2;quadYieldUntil=footRetryAt=0;pushedThisBurst.clear();posture(IDLE);
    }
    private void posture(OutlandsChimera.Action s){if(mob.action()!=s)mob.begin(s);}
    private Vec3 center(LivingEntity e){return e.getBoundingBox().getCenter();}
    private Vec3 muzzle(String socket){return mob.position().add(mob.firingPose().socket(socket));}
    private BlockHitResult clip(Vec3 from,Vec3 to){return mob.weaponSight().trace(mob,from,to);}
    private boolean clear(Vec3 a,Vec3 b){return clip(a,b).getType()==HitResult.Type.MISS;}

    /** Fixed Blockbench release pose. Off-centre sockets are measured about their joints, not fed back into the next turn. */
    private final class Mount {
        final Vec3 pivot;
        final double side,hingeAhead,hingeHeight,nose,above;
        final float restYaw,restPitch,min,max;
        float yaw,pitch;
        boolean blocked;
        final OutlandsChimera.Action release;
        final int releaseTick;
        final String socket;
        final OutlandsChimeraRig.Pose releasePose=OutlandsChimeraRig.INSTANCE.mountPose();
        Mount(OutlandsChimera.Action release,int releaseTick,String socket){
            this.release=release;this.releaseTick=releaseTick;this.socket=socket;
            var pose=releasePose.sample(release,releaseTick,0,0,0);
            pivot=pose.socket("turret_pivot");Vec3 hinge=pose.hinge(socket),tip=pose.socket(socket),dir=pose.forward(socket);
            restYaw=OutlandsChimera.bearing(dir);restPitch=OutlandsChimera.elevation(dir);
            double x=dir.x/dir.horizontalDistance(),z=dir.z/dir.horizontalDistance();
            side=(tip.x-pivot.x)*z-(tip.z-pivot.z)*x;
            hingeAhead=(hinge.x-pivot.x)*x+(hinge.z-pivot.z)*z;hingeHeight=hinge.y-pivot.y;
            Vec3 offset=tip.subtract(hinge);nose=offset.dot(dir);
            above=offset.y*dir.horizontalDistance()-(offset.x*x+offset.z*z)*dir.y;
            boolean top=socket.equals("gun");min=top?OutlandsChimeraRig.GUN_UP:OutlandsChimeraRig.MAIN_UP;max=top?OutlandsChimeraRig.GUN_DOWN:OutlandsChimeraRig.MAIN_DOWN;
        }
        boolean plan(LivingEntity e){
            blocked=false;
            double b=Math.toRadians(mob.body()),cos=Math.cos(b),sin=Math.sin(b);
            Vec3 p=mob.position().add(pivot.x*cos-pivot.z*sin,pivot.y,pivot.x*sin+pivot.z*cos),end=center(e),d=end.subtract(p);
            double r=d.horizontalDistance(),flat2=r*r-side*side,rise=d.y-hingeHeight;
            // Inside the offset joint radius there is no ballistic solution, but there is still a bearing to follow.
            yaw=r<.001?mob.yaw():OutlandsChimera.bearing(d)-restYaw;
            pitch=Mth.clamp((float)-Math.toDegrees(Math.atan2(rise,Math.max(0,r-hingeAhead)))-restPitch,min,max);
            if(flat2<=0)return false;
            double ahead=Math.sqrt(flat2)-hingeAhead,hyp=Math.hypot(ahead,rise);
            if(ahead<=0 || hyp<=Math.abs(above))return false;
            double heading=Math.atan2(-d.x,d.z)+Math.asin(side/r),tilt=Math.asin(above/hyp)-Math.atan2(rise,ahead);
            yaw=Mth.wrapDegrees((float)Math.toDegrees(heading)-restYaw);
            float required=(float)Math.toDegrees(tilt)-restPitch;pitch=Mth.clamp(required,min,max);
            double length=Math.sqrt(hyp*hyp-above*above)-nose;
            if(length<0)return false;
            var actual=releasePose.sample(release,releaseTick,mob.body(),yaw,pitch);
            if(required!=pitch || actual.appliedPitch(socket)!=pitch)return reaches(actual,socket,e,this==energy);
            Vec3 axis=new Vec3(-Math.sin(heading)*Math.cos(tilt),-Math.sin(tilt),Math.cos(heading)*Math.cos(tilt));
            Vec3 tip=end.subtract(axis.scale(length));blocked=!clear(p,tip) || !clear(tip,end);return !blocked;
        }
    }
    private boolean reaches(OutlandsChimeraRig.Pose pose,String socket,LivingEntity e,boolean area){
        Vec3 tip=mob.position().add(pose.socket(socket));if(!clear(mob.position().add(pose.socket("turret_pivot")),tip))return false;
        AABB box=e.getBoundingBox();double depth=tip.distanceTo(box.getCenter())+e.getBbWidth()+e.getBbHeight()+3;
        BlockHitResult block=clip(tip,tip.add(pose.forward(socket).scale(depth)));Vec3 end=block.getLocation();
        AABB direct=area?box:box.inflate(socket.equals("gun")?.06:.20);
        if(direct.contains(tip) || direct.clip(tip,end).isPresent())return true;
        return area && block.getType()==HitResult.Type.BLOCK && mob.weaponSight().loaded(block.getBlockPos()) && box.distanceToSqr(end)<=9 &&
                clear(end.add(Vec3.atLowerCornerOf(block.getDirection().getNormal()).scale(.001)),center(e));
    }
    private boolean steerMount(Mount mount,LivingEntity target){
        float wantYaw=mount.yaw,wantPitch=mount.pitch;
        var foot=mob.footAction();
        if(mount==energy && foot!=null){
            // The planted chassis tilts under the independent turret. Correct the released bore, not the animated backswing.
            float contactAge=mob.footAge(0)+(mob.action()==ENERGY?Math.max(0,7-mob.age(0)):7);
            var pose=reference.sampleVisual(ENERGY,7,mob.body(),wantYaw,wantPitch,null,0,1,-1,false,-1,0,0,0,foot,contactAge);
            Vec3 to=center(target).subtract(mob.position().add(pose.socket("muzzle"))),axis=pose.forward("muzzle");
            wantYaw+=Mth.wrapDegrees(OutlandsChimera.bearing(to)-OutlandsChimera.bearing(axis));
            wantPitch=Mth.clamp(wantPitch+OutlandsChimera.elevation(to)-OutlandsChimera.elevation(axis),mount.min,mount.max);
        }else if(mount==gun || mount==returnGun){
            // Pitch rotates the offset gun before its authored sweep. Correct the midpoint, not every bullet's spread.
            var pose=reference.sample(GUN,mount.releaseTick,mob.body(),wantYaw,wantPitch);
            Vec3 to=center(target).subtract(mob.position().add(pose.socket("gun"))),axis=pose.forward("gun");
            wantYaw+=Mth.wrapDegrees(OutlandsChimera.bearing(to)-OutlandsChimera.bearing(axis));
            wantPitch=Mth.clamp(wantPitch+OutlandsChimera.elevation(to)-OutlandsChimera.elevation(axis),mount.min,mount.max);
        }
        float dy=Mth.wrapDegrees(wantYaw-mob.yaw()),dp=wantPitch-mob.pitch();
        // Only an actual surface within the splash counts. A near miss in empty air is not an explosion.
        if(mount==energy && foot==null && Math.abs(dy)<=8 && Math.abs(dp)<=8 && reaches(reference.sample(ENERGY,7,mob.body(),mob.yaw(),mob.pitch()),"muzzle",target,true))return true;
        mob.aim(mob.yaw()+Mth.clamp(dy,-3,3),mob.pitch()+Mth.clamp(dp,-3,3));
        return Math.abs(dy)<=3 && Math.abs(dp)<=3;
    }
    private void faceTarget(Mount mount,LivingEntity e){
        mount.plan(e);mob.aim(Mth.approachDegrees(mob.yaw(),mount.yaw,3),Mth.approach(mob.pitch(),mount.pitch,3));
    }
    private void levelTurret(){mob.aim(Mth.approachDegrees(mob.yaw(),mob.body(),4),Mth.approachDegrees(mob.pitch(),0,3));}
    private void enter(OutlandsChimera.Action a,LivingEntity target){
        long now=mob.level().getGameTime();locked=target;fired=false;laserDir=null;pushedThisBurst.clear();
        if(a==GUN || a==LASER)mob.setShotReach(0);
        if(a==GUN)mob.gunReady=now+GUN_CD;if(a==LASER)mob.laserReady=now+LASER_CD;
        if(a==MISSILE){nextTube=0;lastGroundTick=0;mob.missileReady=now+MISSILE_CD;}
        if(a==QUAD)mob.quadReady=now+QUAD_CD;
        if(a==ENERGY)failedEnergyId=-1;
        mob.begin(a);
    }
    private void cancelWindup(OutlandsChimera.Action a){
        if(a==ENERGY && !fired && locked!=null){failedEnergyId=locked.getId();clearEnergyTicks=0;lastClearTick=-2;}
        if(a==LASER || a==GUN)mob.setShotReach(0);
        locked=null;laserDir=null;posture(AIM);
    }
    private boolean energyCanStart(LivingEntity target,boolean solution,long now){
        if(failedEnergyId!=target.getId())return solution;
        // Only a failed windup needs a stable window. A successful cast never taxes the next shot.
        if(!solution || lastClearTick!=now-1)clearEnergyTicks=0;
        lastClearTick=now;
        if(solution && clearEnergyTicks<energy.releaseTick)clearEnergyTicks++;
        return clearEnergyTicks==energy.releaseTick;
    }
    private LivingEntity nearEnemy(){
        double reach=close?7:6;AABB body=mob.getBoundingBox();nearGap=Double.MAX_VALUE;LivingEntity best=null;
        // Keep only the nearest qualifying enemy; spectators and incidental mobs never suppress weapons.
        mob.level().getEntities(LIVING,body.inflate(reach+.001),visibleEnemy,neighbours);
        for(int i=0;i<neighbours.size();i++){
            LivingEntity e=neighbours.get(i);
            // A flyer above the hull cannot be stamped on and must not pin the chassis in place.
            if(e.getBoundingBox().minY>=body.maxY)continue;
            double gap=boxGap(body,e.getBoundingBox());
            if(gap<=reach*reach && (gap<nearGap || gap==nearGap && e==mob.getTarget())){nearGap=gap;best=e;}
        }
        neighbours.clear();close=best!=null;return best;
    }
    /** One owner for ranged chassis motion. Neither closing distance nor circling changes the upper attack clock. */
    private final class CombatFootwork {
        private final BlockPos.MutableBlockPos floor=new BlockPos.MutableBlockPos();
        private int side=1;
        private long nextProbe,reverseAt,nextShift,shiftUntil;
        private double goalX,goalZ;
        private boolean moving,followingPath,shifting;
        private int closingId=-1;
        private double probeX,probeZ,pathTargetX,pathTargetZ;

        void trackRange(LivingEntity primary){
            int id=-1;
            if(primary!=null){
                double limit=closingOn(primary)?CHASE_STOP:CHASE_START;
                if(horizontalGapSqr(mob.getBoundingBox(),primary.getBoundingBox())>limit*limit)id=primary.getId();
            }
            if(id!=closingId){stop();closingId=id;nextProbe=0;}
        }
        boolean closingOn(LivingEntity e){return e!=null && e.getId()==closingId;}
        void stop(){
            if(!moving)return;
            moving=false;shifting=false;mob.sidestep(false);
            if(followingPath){mob.getNavigation().stop();followingPath=false;}
            mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        }
        void tick(LivingEntity e,long now){
            if(shifting){stop();nextProbe=now;}
            if(closingOn(e)){closeIn(e,now);return;}
            if(!mob.getNavigation().isDone())mob.getNavigation().stop();
            if(e==null || !mob.onGround() || mob.isInWater()){stop();return;}
            if(now>=reverseAt){side=-side;reverseAt=now+60+mob.getRandom().nextInt(21);stop();nextProbe=now;}
            double dx=goalX-mob.getX(),dz=goalZ-mob.getZ();
            if(moving && (dx*dx+dz*dz<.16 || (mob.tickCount%5==0 && !safeLane(e,dx,dz))))stop();
            if(!moving){
                if(now<nextProbe)return;
                nextProbe=now+12;
                if(!choose(e,side)){
                    if(!choose(e,-side))return;
                    side=-side;
                }
                moving=true;mob.sidestep(true);
            }
            mob.getMoveControl().setWantedPosition(goalX,mob.getY(),goalZ,.65);
        }
        // A search only gets a frozen sighting, never a path to the hidden entity.
        void reposition(Vec3 point,boolean searching,long now){
            if(!shifting){stop();mob.getNavigation().stop();}
            if(!mob.onGround() || mob.isInWater()){stop();return;}
            double x=mob.getX(),z=mob.getZ();
            if(shifting){
                double dx=goalX-x,dz=goalZ-z;
                if(dx*dx+dz*dz<.16 || now>=shiftUntil || !knownLane(x,z,goalX,goalZ)
                        || mob.tickCount%4==0 && !clearGround(dx,dz))stop();
            }
            if(!shifting){
                if(now<nextShift)return;
                nextShift=now+12;
                double dx=point.x-x,dz=point.z-z,range=Math.hypot(dx,dz);
                if(range<.25){
                    double heading=Math.toRadians(mob.body());
                    dx=-Math.sin(heading);dz=Math.cos(heading);
                }else{dx/=range;dz/=range;}
                if(searching){
                    double sx=4*side*dz,sz=-4*side*dx;
                    // Prefer a clear view around a corner; a wider obstruction may take a second step.
                    if(!shift(sx,sz,point) && !shift(-sx,-sz,point)
                            && !(range>14 && shift(dx*4,dz*4,null)) && !shift(sx,sz,null) && !shift(-sx,-sz,null))return;
                }else{
                    // Open the angle without pulling the target into the long-range chase band.
                    double step=Math.min(4,CHASE_START-range);
                    if(step<.5)return;
                    double backX=-dx*step,backZ=-dz*step;
                    if(!shift(backX,backZ,point) && !shift(-backZ*side,backX*side,point)
                            && !shift(backZ*side,-backX*side,point))return;
                }
                shifting=moving=true;shiftUntil=now+36;mob.sidestep(true);
            }
            mob.getMoveControl().setWantedPosition(goalX,mob.getY(),goalZ,.8);
        }
        private boolean shift(double dx,double dz,Vec3 sight){
            double x=mob.getX(),z=mob.getZ();
            if(!knownLane(x,z,x+dx,z+dz))return false;
            if(sight!=null && (!clear(mob.getEyePosition().add(dx,0,dz),sight)
                    || !clear(muzzle("turret_pivot").add(dx,0,dz),sight)))return false;
            if(!clearGround(dx,dz) || !supported(x+dx*.25,z+dz*.25) || !supported(x+dx*.75,z+dz*.75))return false;
            goalX=x+dx;goalZ=z+dz;return true;
        }
        private void closeIn(LivingEntity e,long now){
            var nav=mob.getNavigation();
            if(mob.isInWater() || !mob.onGround() && !followingPath){stop();return;}
            if(followingPath && nav.isDone()){stop();nextProbe=now;}
            if(now>=nextProbe){
                nextProbe=now+16;
                double x=mob.getX(),z=mob.getZ(),mx=x-probeX,mz=z-probeZ;
                if(moving && mx*mx+mz*mz<.01){stop();return;} // Terrain or another entity may have closed the route.
                probeX=x;probeZ=z;
                double tx=e.getX()-pathTargetX,tz=e.getZ()-pathTargetZ;
                if(followingPath && tx*tx+tz*tz<36)return;
                double dx=e.getX()-x,dz=e.getZ()-z,range=Math.hypot(dx,dz);
                if(range<1){stop();return;}
                dx/=range;dz/=range;
                if(knownLane(x,z,x+4.5*dx,z+4.5*dz) && clearGround(4.5*dx,4.5*dz)){
                    nav.stop();followingPath=false;goalX=x+4.5*dx;goalZ=z+4.5*dz;
                }else{
                    // Search for a reachable local waypoint, never the distant entity or a partial path into a wall.
                    stop();nav.stop();
                    double endX=x+20*dx,endZ=z+20*dz;
                    if(!knownLane(x,z,endX,endZ))return;
                    double half=mob.getBbWidth()*.5;
                    Path route=nav.createPath(endX-half,mob.getY(),endZ-half,0);
                    if(route==null || !route.canReach() || route.isDone() || !knownRoute(route) || !nav.moveTo(route,1))return;
                    followingPath=true;pathTargetX=e.getX();pathTargetZ=e.getZ();
                }
                moving=true;mob.sidestep(true);
            }
            if(moving && !followingPath)mob.getMoveControl().setWantedPosition(goalX,mob.getY(),goalZ,1);
        }
        private boolean knownRoute(Path route){
            double x0=mob.getX(),z0=mob.getZ(),x1=x0,z1=z0,offset=(int)(mob.getBbWidth()+1)*.5;
            for(int i=route.getNextNodeIndex();i<route.getNodeCount();i++){
                var node=route.getNode(i);double x=node.x+offset,z=node.z+offset;
                x0=Math.min(x0,x);z0=Math.min(z0,z);x1=Math.max(x1,x);z1=Math.max(z1,z);
            }
            return knownLane(x0,z0,x1,z1);
        }
        private boolean knownLane(double x,double z,double endX,double endZ){
            double r=mob.getBbWidth()*.5,minX=Math.min(x,endX)-r,minZ=Math.min(z,endZ)-r,
                    maxX=Math.max(x,endX)+r,maxZ=Math.max(z,endZ)+r;
            var border=mob.level().getWorldBorder();
            if(minX<border.getMinX() || maxX>border.getMaxX() || minZ<border.getMinZ() || maxZ>border.getMaxZ())return false;
            var chunks=mob.level().getChunkSource(); // Include the neighbour blocks probed by the swept hull collision check.
            for(int cx=(Mth.floor(minX)-1)>>4;cx<=(Mth.floor(maxX)+1)>>4;cx++)
                for(int cz=(Mth.floor(minZ)-1)>>4;cz<=(Mth.floor(maxZ)+1)>>4;cz++)if(chunks.getChunkNow(cx,cz)==null)return false;
            return true;
        }
        private boolean choose(LivingEntity e,int sign){
            double x=e.getX()-mob.getX(),z=e.getZ()-mob.getZ(),range=Math.hypot(x,z);
            if(range<1)return false;
            double stride=Math.min(4.5,range*.22),inward=range-Math.sqrt(range*range-stride*stride);
            double dx=(inward*x+sign*stride*z)/range,dz=(inward*z-sign*stride*x)/range;
            if(!safeLane(e,dx,dz))return false;
            goalX=mob.getX()+dx;goalZ=mob.getZ()+dz;return true;
        }
        private boolean safeLane(LivingEntity e,double dx,double dz){
            AABB box=mob.getBoundingBox();
            return boxGap(box.move(dx,0,dz),e.getBoundingBox())>36 && clearGround(dx,dz)
                    && clear(muzzle("turret_pivot").add(dx,0,dz),center(e));
        }
        private boolean clearGround(double dx,double dz){
            return mob.level().noCollision(mob,mob.getBoundingBox().deflate(.001).expandTowards(dx,0,dz))
                    && supported(mob.getX()+dx*.5,mob.getZ()+dz*.5) && supported(mob.getX()+dx,mob.getZ()+dz);
        }
        private boolean supported(double x,double z){
            double foot=mob.getBbWidth()*.48;
            return solid(x,z) && solid(x-foot,z-foot) && solid(x-foot,z+foot) && solid(x+foot,z-foot) && solid(x+foot,z+foot);
        }
        private boolean solid(double x,double z){
            double y=mob.getY();
            return mob.level().loadedAndEntityCanStandOn(floor.set(x,y-.05,z),mob) && mob.level().getFluidState(floor.set(x,y+.02,z)).isEmpty();
        }
    }
    private void walkTo(LivingEntity target,boolean deployed){
        var walk=deployed?CLOSE_WALK:WALK;float want=OutlandsChimera.bearing(center(target).subtract(mob.position()));
        if(!mob.action().gait() && Math.abs(Mth.wrapDegrees(want-mob.body()))>12){
            mob.getNavigation().stop();posture(deployed?TURN_AIM:TURN);mob.chassis(Mth.approachDegrees(mob.body(),want,1.5625f));if(deployed)faceTarget(energy,target);else levelTurret();return;
        }
        boolean start=mob.action()!=walk && !mob.action().startingWalk();mob.advanceWalk(deployed);if(deployed)faceTarget(energy,target);else levelTurret();
        float speed=OutlandsChimera.gaitSpeed(mob.action(),mob.age(0));
        if(start || pursuitId!=target.getId() || mob.tickCount%12==0){
            pursuitId=target.getId();
            if(!mob.getNavigation().moveTo(target,speed))mob.getNavigation().stop();
        }
        mob.getNavigation().setSpeedModifier(speed);
    }
    private boolean finishWalking(){
        if(!mob.action().gait())return false;
        if(!mob.settlingWalk()){mob.getNavigation().stop();return false;}
        mob.getNavigation().setSpeedModifier(OutlandsChimera.gaitSpeed(mob.action(),mob.age(0)));
        return true;
    }
    private void acquire(LivingEntity target,int t){
        energy.plan(target);float yaw=energy.yaw;
        acquireTravel+=Mth.wrapDegrees(yaw-acquireYaw-acquireTravel);
        float w=reference.acquisitionWeight(t);
        mob.aim(acquireYaw+w*acquireTravel,Mth.lerp(w,acquirePitch,energy.pitch));
    }
    private void plantChassis(){
        footwork.stop();mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        // Brake once on commitment, not every tick (external impulses and gravity are still real).
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
    }
    private boolean quadAttack(LivingEntity target,long now){
        if(now<quadYieldUntil)return false;
        Vec3 offset=center(target).subtract(mob.position());
        float want=offset.horizontalDistanceSqr()<.01?mob.body():OutlandsChimera.bearing(offset)-quadBias;
        Vec3 point=mob.position().add(reference.sample(QUAD,57,want,want,0).socket("quad_impact"));
        var floor=clip(point.add(0,1.5,0),point.add(0,-2,0));
        if(floor.getType()==HitResult.Type.MISS || !mob.weaponSight().loaded(floor.getBlockPos()))return false;
        Vec3 ground=floor.getLocation().add(0,.035,0);AABB bounds=target.getBoundingBox();
        if(bounds.minY>ground.y+2.25 || bounds.maxY<ground.y-2.25 || !clear(ground.add(0,.25,0),center(target)))return false;
        float error=Math.abs(Mth.wrapDegrees(want-mob.body()));
        if(error>3){
            // Changing the nearest foot threat must not buy another full turn in the same attempt.
            if(lastQuadTurn!=now-1)quadTurnStart=now;
            if(now==quadTurnStart || error<bestQuadError-1){bestQuadError=error;quadProgressAt=now;}
            lastQuadTurn=now;
            if(now-quadProgressAt>=12 || now-quadTurnStart>=QUAD_TURN_LIMIT){
                quadYieldUntil=now+ACQUIRE.duration+BRACE.duration+energy.releaseTick;
                return false;
            }
            mob.getNavigation().stop();posture(TURN_AIM);mob.chassis(Mth.approachDegrees(mob.body(),want,1.5625f));faceTarget(energy,target);return true;
        }
        plantChassis();mob.chassis(want);levelTurret();enter(QUAD,target);return true;
    }
    /** Returns true only if the chassis needs to take an approach step instead of planting. */
    private boolean approachFoot(LivingEntity target,boolean finishShot){
        AABB bounds=target.getBoundingBox();
        OutlandsChimera.Action selected=null;
        Vec3 nearest=null;
        double nearestDistance=Double.MAX_VALUE, strikeDistance=Double.MAX_VALUE;
        // All six contact locators are fixed in chassis space, so the candidate poses share one sample.
        var pose=reference.sample(ARM,FOOT_CONTACT_TICK,mob.body(),mob.yaw(),mob.pitch());
        for(var foot:FOOT_SLAMS){
            Vec3 point=mob.position().add(pose.socket(foot.footImpact));
            double dx=point.x-Mth.clamp(point.x,bounds.minX,bounds.maxX);
            double dz=point.z-Mth.clamp(point.z,bounds.minZ,bounds.maxZ);
            double distance=dx*dx+dz*dz;
            if(distance<nearestDistance){nearestDistance=distance;nearest=point;}
            if(distance>FOOT_START_REACH*FOOT_START_REACH || distance>=strikeDistance)continue;
            var ground=clip(point.add(0,1.5,0),point.add(0,-2,0));
            if(ground.getType()==HitResult.Type.MISS)continue;
            var hit=ground.getLocation().add(0,.035,0);
            if(bounds.minY>hit.y+2.25 || bounds.maxY<hit.y-2.25 || !clear(hit.add(0,.25,0),center(target)))continue;
            selected=foot;strikeDistance=distance;
        }
        if(selected!=null){plantChassis();mob.plant(selected);mob.armReady=mob.level().getGameTime()+ARM_CD;return false;}
        if(finishShot || nearest==null)return false;
        return stepIntoReach(target,nearest);
    }
    private boolean stepIntoReach(LivingEntity target,Vec3 nearest){
        long now=mob.level().getGameTime();int id=target.getId();
        if(stepTarget!=id){stepTarget=id;footStepTick=-2;footRetryAt=0;}
        if(now<footRetryAt)return false;
        boolean start=footStepTick!=now-1;
        if(start || now-footProgressAt>=CLOSE_WALK_START.duration+8){
            double dx=mob.getX()-footProgressX,dz=mob.getZ()-footProgressZ;
            if(!start && dx*dx+dz*dz<.01)return deferStep(now);
            footProgressAt=now;footProgressX=mob.getX();footProgressZ=mob.getZ();
        }
        var nav=mob.getNavigation();Vec3 step=center(target).subtract(nearest);
        // The chassis is ten blocks wide: a legal small correction can be inside vanilla's waypoint tolerance.
        double scale=2/Math.max(2,step.horizontalDistance()),dx=step.x*scale,dz=step.z*scale;
        boolean direct=mob.onGround() && !mob.isInWater() && footwork.supported(mob.getX()+dx*.5,mob.getZ()+dz*.5)
                && footwork.supported(mob.getX()+dx,mob.getZ()+dz) && !mob.level().getBlockCollisions(mob,
                mob.getBoundingBox().deflate(.001).expandTowards(dx,0,dz)).iterator().hasNext();
        if(direct)nav.stop();
        else if(start || nav.isDone() || mob.tickCount%12==0){
            // A partial path ending against a wall is not a successful approach. Leave the turret available.
            var path=nav.createPath(mob.getX()+step.x,mob.getY(),mob.getZ()+step.z,0);
            if(path==null || !path.canReach() || path.isDone() || !nav.moveTo(path,0))return deferStep(now);
        }
        footStepTick=now;mob.advanceWalk(true);
        float speed=OutlandsChimera.gaitSpeed(mob.action(),mob.age(0));
        if(direct)mob.getMoveControl().setWantedPosition(mob.getX()+dx,mob.getY(),mob.getZ()+dz,speed);
        else nav.setSpeedModifier(speed);
        faceTarget(energy,target);return true;
    }
    private boolean deferStep(long now){
        mob.getNavigation().stop();footRetryAt=now+20;footStepTick=-2;return false;
    }
    private void tickPlant(){
        var foot=mob.footAction();if(foot==null)return;
        int t=(int)mob.footAge(0);
        if(t>=foot.duration){mob.liftPlant();if(mob.action()==foot)posture(AIM);}
        else if(t==FOOT_CONTACT_TICK-1){
            var ground=slamGround(false);
            if(ground.getType()!=HitResult.Type.MISS)mob.soundAt(ModSounds.ARM_IMPACT.get(),ground.getLocation(),1f);
        }else if(t==FOOT_CONTACT_TICK)slam(false);
    }
    private LivingEntity cannonTarget(long now,LivingEntity primary){
        // Keep a paid-for lock even if vanilla now targets the enemy under a foot. Never set the vanilla target here.
        if(mob.enemy(tracked) && (energy.plan(tracked) || energy.blocked && (lostSince<0 || now-lostSince<SIGHT_GRACE)))return tracked;
        if(mob.enemy(primary) && primary!=tracked && energy.plan(primary))return primary;
        if(now>=nextCannonScan){
            nextCannonScan=now+12;
            mob.level().getEntities(LIVING,mob.getBoundingBox().inflate(48),visibleEnemy,neighbours);
            LivingEntity best=null;double distance=Double.MAX_VALUE;
            for(int i=0;i<neighbours.size();i++){
                LivingEntity e=neighbours.get(i);double d=mob.distanceToSqr(e);
                if(d<distance && e!=tracked && e!=primary && energy.plan(e)){best=e;distance=d;}
            }
            neighbours.clear();if(best!=null)return best;
        }
        return mob.enemy(tracked)?tracked:mob.enemy(primary)?primary:null;
    }
    private void blind(long now,LivingEntity target,boolean legsBusy,boolean mobile){
        if(target==null || target.getId()!=lastSeenId)lastSeen=null;
        if(lostSince<0)lostSince=now;
        var a=mob.action();
        if(now-lostSince<SIGHT_GRACE){
            footwork.stop();mob.getNavigation().stop();
            // Do not bank missed tubes or start a new shot while hidden. Already launched projectiles own themselves.
            if(!fired && (a==ENERGY && mob.age(0)>=energy.releaseTick || a==LASER && mob.age(0)>=laser.releaseTick))cancelWindup(a);
            else if(a==MISSILE || a==GUN || a==DEPLOY || a==QUAD){locked=null;posture(AIM);}
            return;
        }
        locked=null;tracked=null;braced=false;laserDir=null;
        if(a!=SEARCH){footwork.stop();mob.getNavigation().stop();mob.begin(SEARCH);}
        float age=mob.age(0);
        if(mobile && lastSeen!=null && age<SEARCH_MOVE_TICKS)footwork.reposition(lastSeen,true,now);
        else footwork.stop();
        if(age>=SEARCH.duration && !legsBusy){lastSeen=null;levelTurret();mob.begin(FOLD);}
    }
    @Override public void tick(){
        if(!mob.isAlive())return;
        long now=mob.level().getGameTime();LivingEntity primary=mob.getTarget();boolean valid=mob.enemy(primary);
        if(valid && !mob.encounterStarted){mob.encounterStarted=true;mob.quadReady=now+QUAD_CD;}
        boolean primaryVisible=valid && mob.hasLineOfSight(primary);
        footwork.trackRange(primaryVisible?primary:null);
        tickPlant();var a=mob.action();int t=(int)mob.age(0);
        if(a==QUAD && t<QUAD.duration){levelTurret();if(t==57)slam(true);return;}
        LivingEntity near=nearEnemy();
        if(!a.deployed && primaryVisible){lastSeenId=primary.getId();lastSeen=center(primary);}
        if((a==DEPLOY || a==FOLD) && t<a.duration){if(near!=null && a==DEPLOY)faceTarget(energy,near);else if(a==FOLD)levelTurret();return;}
        if(!a.deployed && a!=DEPLOY){
            double discovery=mob.getAttributeValue(Attributes.FOLLOW_RANGE);
            if(near!=null || primaryVisible && (footwork.closingOn(primary) || !primary.onGround()
                    || primary.getBoundingBox().minY>=mob.getBoundingBox().maxY || energy.plan(primary) || gun.plan(primary) || salvoGround(primary)!=null)){
                if(near==null && finishWalking())return;
                mob.getNavigation().stop();tracked=null;braced=false;lostSince=-1;pursuitId=-1;opener=!close;mob.begin(DEPLOY);
                if(!mob.startedCombat){mob.startedCombat=true;mob.gunReady=now+GUN_CD;mob.laserReady=now+LASER_CD;}
            }else if(primaryVisible && !footwork.closingOn(primary) && mob.distanceToSqr(primary)<=discovery*discovery)walkTo(primary,false);
            else if(!finishWalking()){levelTurret();posture(IDLE);}
            return;
        }
        boolean casting=a.ranged() && t<a.duration && mob.enemy(locked);
        if(near!=null){
            opener=false;footwork.stop();
            if(mob.footAction()==null && !casting && nearGap<=36 && now>=mob.quadReady && quadAttack(near,now))return;
            // Only an actual planted foot reserves the gun, laser and racks; proximity does not cancel a paid cast.
            if(mob.footAction()==null && (!casting || a==ENERGY) && nearGap<=16 && now>=mob.armReady)approachFoot(near,true);
        }else if(finishWalking())return;
        boolean planted=mob.footAction()!=null,mobile=near==null && !planted;
        // Threat selection and foot placement must not redirect a committed weapon mid-animation.
        LivingEntity target;
        if(casting)target=locked;
        else if(planted)target=cannonTarget(now,primary);
        else if(mob.preparingShot() && mob.enemy(tracked))target=tracked;
        else target=valid?primary:near;
        if(target==null || !(target==primary?primaryVisible:mob.hasLineOfSight(target))){
            blind(now,target,planted,mobile);return;
        }
        lastSeenId=target.getId();lastSeen=center(target);
        boolean pivotClear=clear(muzzle("turret_pivot"),lastSeen);
        boolean canEnergy=pivotClear && energy.plan(target),startEnergy=energyCanStart(target,canEnergy,now),other=!planted && (!opener || !startEnergy);
        if(!pivotClear || !casting && !canEnergy && energy.blocked && !(other && (now>=mob.gunReady && gun.plan(target)
                || now>=mob.laserReady && laser.plan(target) || now>=mob.missileReady && salvoGround(target)!=null))){
            if(!casting && mobile && footwork.closingOn(target)){faceTarget(energy,target);posture(AIM);footwork.tick(target,now);}
            else blind(now,target,planted,mobile);
            return;
        }
        lostSince=-1;
        a=mob.action();t=(int)mob.age(0);
        if(tracked!=target){
            footwork.stop();mob.getNavigation().stop();tracked=target;locked=null;laserDir=null;braced=false;
            acquireYaw=mob.yaw();acquirePitch=mob.pitch();acquireTravel=0;mob.begin(ACQUIRE);acquire(target,0);return;
        }
        if(casting){
            if(mobile)footwork.tick(target,now);else mob.getNavigation().stop();
            if(a==MISSILE)salvo(t);else ranged(a,t);return;
        }
        if(a==ACQUIRE){acquire(target,t);if(t<ACQUIRE.duration)return;}
        if(a==BRACE && t<BRACE.duration){if(canEnergy)steerMount(energy,target);else faceTarget(energy,target);return;}
        if(a==BRACE)braced=true;
        boolean canGun=other && now>=mob.gunReady && gun.plan(target);
        boolean canLaser=other && now>=mob.laserReady && laser.plan(target);
        Vec3 mark=other && now>=mob.missileReady ? salvoGround(target) : null;
        var next=canLaser && (!canGun || mob.laserReady<=mob.gunReady)?LASER:canGun?GUN:ENERGY;
        if(mark!=null && (next==ENERGY || mob.missileReady<=(next==GUN?mob.gunReady:mob.laserReady)))next=MISSILE;
        if(next==ENERGY && !startEnergy){
            if(mobile && !canEnergy && (!footwork.closingOn(target) || target.getBoundingBox().minY>=mob.getBoundingBox().maxY)){
                faceTarget(energy,target);posture(AIM);
                if(mob.age(0)>=SIGHT_GRACE)footwork.reposition(lastSeen,false,now);
                else footwork.stop();
                return;
            }
            if(mobile && footwork.closingOn(target)){faceTarget(energy,target);posture(AIM);footwork.tick(target,now);return;}
            footwork.stop();
            if(!canEnergy && near!=null && !planted && now>=mob.armReady && approachFoot(near,false))return;
            mob.getNavigation().stop();faceTarget(energy,target);posture(mob.footAction()!=null?mob.footAction():AIM);return;
        }
        if(!braced){footwork.stop();mob.getNavigation().stop();mob.begin(BRACE);return;}
        if(mobile)footwork.tick(target,now);else mob.getNavigation().stop();
        if(next==MISSILE){
            if(!steerRack(target)){posture(AIM);return;}
            salvoMark=mark; // The target may jump before the first tube opens.
            enter(MISSILE,target);
        }else if(steerMount(next==GUN?gun:next==LASER?laser:energy,target))enter(next,target);
        else posture(AIM);
    }
    private Vec3 salvoGround(LivingEntity e){
        if(!e.onGround() || !clear(muzzle("turret_pivot"),center(e)))return null;
        return groundBelow(e.position());
    }
    private Vec3 groundBelow(Vec3 foot){
        var hit=clip(foot.add(0,.15,0),foot.add(0,-1.5,0));
        return hit.getType()==HitResult.Type.MISS || !mob.weaponSight().loaded(hit.getBlockPos()) ? null : hit.getLocation();
    }
    private boolean steerRack(LivingEntity e){
        float want=OutlandsChimera.bearing(e.position().subtract(muzzle("turret_pivot")));
        energy.plan(e);mob.aim(Mth.approachDegrees(mob.yaw(),want,3),Mth.approach(mob.pitch(),energy.pitch,3));
        return Math.abs(Mth.wrapDegrees(want-mob.yaw()))<=3; // Side racks inherit yaw, not barrel elevation.
    }
    private void salvo(int t){
        if(nextTube==OutlandsChimeraRig.TUBES)return;
        // tick() already checked the locked enemy, eye sight and turret sight. Never track an airborne landing.
        if(locked.onGround()){
            salvoMark=groundBelow(locked.position());
            if(salvoMark==null){cancelWindup(MISSILE);return;}
            lastGroundTick=t;
            steerRack(locked);
        }else if(t-lastGroundTick>SALVO_GROUND_GRACE){cancelWindup(MISSILE);return;}
        while(nextTube<OutlandsChimeraRig.TUBES && t>OutlandsChimeraRig.INSTANCE.releaseTick(nextTube))nextTube++;
        while(nextTube<OutlandsChimeraRig.TUBES && t==OutlandsChimeraRig.INSTANCE.releaseTick(nextTube)){
            int slot=nextTube++;
            if(!locked.onGround()){
                Vec3 surface=groundBelow(salvoMark);
                if(surface==null || surface.distanceToSqr(salvoMark)>1.e-6 || !clear(muzzle("turret_pivot"),salvoMark.add(0,.05,0))){
                    cancelWindup(MISSILE);return;
                }
            }
            var pose=mob.firingPose();Vec3 tip=mob.position().add(pose.tubeTip(slot));
            if(!clear(mob.position().add(pose.socket("turret_pivot")),tip)
                    || !clear(tip,tip.add(pose.tubeForward(slot).scale(.35)))){cancelWindup(MISSILE);return;}
            if(mob.level().addFreshEntity(new OutlandsChimeraMissile((ServerLevel)mob.level(),mob,slot,tip,pose.tubeForward(slot),salvoMark))){
                discharged();mob.soundAt(ModSounds.MISSILE_LAUNCH.get(),tip,.65f);
            }
        }
    }
    private static double horizontalGapSqr(AABB a,AABB b){
        double dx=Math.max(0,Math.max(b.minX-a.maxX,a.minX-b.maxX)),dz=Math.max(0,Math.max(b.minZ-a.maxZ,a.minZ-b.maxZ));return dx*dx+dz*dz;
    }
    private static double boxGap(AABB a,AABB b){double dy=Math.max(0,Math.max(b.minY-a.maxY,a.minY-b.maxY));return horizontalGapSqr(a,b)+dy*dy;}
    private void discharged(){opener=false;fired=true;}
    private void ranged(OutlandsChimera.Action a,int t){
        String socket=a==GUN?"gun":"muzzle";
        if(!fired || a==GUN){
            if(!mob.enemy(locked)){posture(AIM);locked=null;return;}
            Mount mount=a==GUN?(t<40?gun:returnGun):a==LASER?laser:energy;
            if(!mount.plan(locked)){faceTarget(mount,locked);cancelWindup(a);return;}
            steerMount(mount,locked);
        }
        var pose=mob.firingPose();Vec3 p=mob.position().add(pose.socket(socket)),axis=pose.forward(socket);
        if(a==ENERGY){
            if(t!=7)return;
            if(!reaches(pose,socket,locked,true)){cancelWindup(a);return;}
            var bolt=new OutlandsChimeraEnergyBolt((ServerLevel)mob.level(),mob,p,axis,locked);
            if(mob.level().addFreshEntity(bolt)){discharged();mob.soundAt(ModSounds.ENERGY_SHOT.get(),p,.9f);}else cancelWindup(a);
            return;
        }
        if(a==LASER && t==20){
            if(!reaches(pose,socket,locked,false)){cancelWindup(a);return;}
            laserDir=axis;mob.lockBeam(axis);discharged();
        }
        if(a==LASER && laserDir!=null)axis=laserDir;
        // Damage and clients use the same server trace. A moving muzzle can meet a new wall between laser pulses.
        double length=clear(mob.position().add(pose.socket("turret_pivot")),p)?mob.weaponSight().openRay(mob,p,axis,locked.getEyeY()):0;
        mob.setShotReach(length);
        if(a==LASER && laserDir!=null && (t==20 || t==30 || t==40))ray(p,axis,length,true);
        else if(a==GUN && (t>=14 && t<=36 || t>=44 && t<=66) && (t&1)==0){
            if(t==44)pushedThisBurst.clear();
            if(length>0){discharged();ray(p,axis,length,false);}
        }
    }
    private void ray(Vec3 p,Vec3 axis,double length,boolean pierces){
        if(length<=0)return;
        double radius=pierces?.20:.06;Vec3 end=p.add(axis.scale(length)),start=p;
        // Thin segment queries avoid visiting a square of unrelated sections on long diagonal shots.
        for(double d=0;d<length;d+=32){
            double next=Math.min(d+32,length);Vec3 to=p.add(axis.scale(next));
            mob.level().getEntities(LIVING,new AABB(start,to).inflate(radius),mob::canHitWithWeapon,neighbours);
            LivingEntity first=null;double best=Double.MAX_VALUE;
            for(int i=0;i<neighbours.size();i++){
                LivingEntity e=neighbours.get(i);AABB box=e.getBoundingBox().inflate(radius);
                Vec3 hit=box.contains(p)?p:box.clip(p,end).orElse(null);if(hit==null)continue;
                double along=p.distanceTo(hit);if(along<d || next<length && along>=next)continue;
                if(pierces)rayHit(e,axis,true);else if(along<best){best=along;first=e;}
            }
            neighbours.clear();if(first!=null){rayHit(first,axis,false);return;}start=to;
        }
    }
    private void rayHit(LivingEntity e,Vec3 direction,boolean laser){
        int id=e.getId();boolean push=pushedThisBurst.size()<256 && !pushedThisBurst.contains(id);
        if(mob.weaponHit(e,mob.damageSources().mobAttack(mob),laser?10:1.5f,push?(laser?.75:.18):0,direction.x,direction.z) && push)
            pushedThisBurst.add(id);
    }
    private BlockHitResult slamGround(boolean big){
        Vec3 locator=muzzle(big?"quad_impact":mob.footAction().footImpact);
        return clip(locator.add(0,1.5,0),locator.add(0,-2,0));
    }
    private void slam(boolean big){ServerLevel level=(ServerLevel)mob.level();var ground=slamGround(big);
        if(ground.getType()==HitResult.Type.MISS)return;Vec3 p=ground.getLocation().add(0,.035,0);
        mob.soundAt(big?ModSounds.QUAD_IMPACT.get():ModSounds.ARM_IMPALE.get(),ground.getLocation(),big?1f:.4f);
        level.sendParticles(big?ModParticles.MECH_QUAD_WAVE.get():ModParticles.MECH_ARM_WAVE.get(),p.x,p.y,p.z,1,0,0,0,0);
        level.sendParticles(ModParticles.MECH_CHIP.get(),p.x,p.y+.1,p.z,24,.32,.1,.32,.24);
        mob.startSlamWave(p,big);
    }
}
