package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.api.entities.IOwned;
import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.UUID;

public final class OutlandsChimera extends Monster {
    public enum Action {
        IDLE("turret_turn",false,0), WALK("walk",false,0), TURN(null,false,0), DEPLOY("deploy",false,9),
        FOLD("deploy",false,9), AIM("combat_idle",true,0), TURN_AIM("combat_idle",true,0),
        ENERGY("energy_shot",true,20), GUN("gun_sweep",true,83), LASER("laser",true,65),
        ARM("arm_slam","arm_impact_fr"), QUAD("quad_slam",true,80), MISSILE("missile_salvo",true,103),
        CLOSE_WALK("walk",true,0),
        ARM_FL("arm_slam_fl","arm_impact_fl"), ARM_ML("arm_slam_ml","arm_impact_ml"),
        ARM_MR("arm_slam_mr","arm_impact_mr"), ARM_BL("arm_slam_bl","arm_impact_bl"),
        ARM_BR("arm_slam_br","arm_impact_br"),
        WALK_START("walk_start",false,17), WALK_STOP("walk_stop",false,18),
        CLOSE_WALK_START("walk_start",true,17), CLOSE_WALK_STOP("walk_stop",true,18),
        ACQUIRE("target_acquire",true,24), SEARCH("target_search",true,84), BRACE("brace",true,25);
        boolean pivoting(){return this==TURN || this==TURN_AIM;}
        boolean walking(){return this==WALK || this==CLOSE_WALK;}
        boolean startingWalk(){return this==WALK_START || this==CLOSE_WALK_START;}
        boolean stoppingWalk(){return this==WALK_STOP || this==CLOSE_WALK_STOP;}
        boolean gait(){return walking() || startingWalk() || stoppingWalk();}
        boolean ranged(){return this==ENERGY || this==GUN || this==LASER || this==MISSILE;}
        boolean mobileMount(){return this==AIM || this==SEARCH || ranged();}
        @Nullable public final String clip; // No whole-body clip for a folded pivot.
        public final boolean deployed; public final int duration;
        final String footImpact;
        Action(String clip,boolean deployed,int duration){this(clip,deployed,duration,null);}
        Action(String clip,String footImpact){this(clip,true,44,footImpact);}
        Action(String clip,boolean deployed,int duration,String footImpact){
            this.clip=clip;this.deployed=deployed;this.duration=duration;this.footImpact=footImpact;
        }
    }
    private float walkPhase,walkIncrement,strideMix,oldStrideMix,finalWalkAge,finalStrideMix;
    private float gaitAngle,oldGaitAngle,finalGaitAngle;
    private boolean hadStride;
    private float pivotPhase,oldPivotPhase,pivotMix,oldPivotMix,finalPivotPhase,finalPivotMix;
    private float lastObservedBody=Float.NaN;
    private Action lastGaitAction;
    private int lastPushX,lastPushZ;
    private boolean havePushSample;
    private float pushPhase,pushAdvance,pushMix,oldPushMix,pushAngle,oldPushAngle;
    @Nullable private OutlandsChimeraSlamWave slamWave;
    private long clientSoundWindow;
    private Action finalAction,finalFoot;
    private float finalAge,finalBody,finalYaw,finalPitch,finalFootAge;
    private static final Action[] ACTIONS=Action.values();
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> BODY=angleKey(), YAW=angleKey(), PITCH=angleKey(), BEAM_YAW=angleKey(), BEAM_PITCH=angleKey();
    private static final EntityDataAccessor<Boolean> SIDESTEP=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> HIT_CUE=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.LONG);
    // The planted leg has its own epoch. Starting or finishing it must not rewind a charging cannon.
    private static final EntityDataAccessor<Integer> FOOT=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> FOOT_START=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.LONG);
    // Unlike EncounterStarted, this is current, server-owned state and is never saved.
    private static final EntityDataAccessor<Boolean> IN_BATTLE=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.BOOLEAN);
    // Cumulative resolved X/Z travel survives batched updates; a position packet alone can't distinguish a short teleport from a shove.
    private static final int PUSH_UNITS=4096;
    private static final EntityDataAccessor<Integer> PUSH_X=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PUSH_Z=SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SHOT_REACH=angleKey();
    // Zero at rest; otherwise sign selects the tangent and magnitude carries the server's stride phase + 1.
    private static final EntityDataAccessor<Float> PIVOT_STRIDE=angleKey();
    private static EntityDataAccessor<Float> angleKey(){return SynchedEntityData.defineId(OutlandsChimera.class,EntityDataSerializers.FLOAT);}
    private final ServerBossEvent bar=new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS){
        // Both sides already know the tracked entity UUID, including after loading a named boss from disk.
        @Override public UUID getId(){return OutlandsChimera.this.getUUID();}
    };
    private final OutlandsChimeraRig.Pose sockets=OutlandsChimeraRig.INSTANCE.new Pose();
    long gunReady,laserReady,armReady,quadReady,missileReady;
    boolean encounterStarted, startedCombat;
    private float oldBody,oldYaw,oldPitch;
    private Action visualAction,blendFrom;
    private long visualStart;
    private float blendFromAge;
    private final WeaponSight terrain=new WeaponSight(level());
    private int assailantId=-1,pendingAssailantId=-1,hiddenTarget=-1;
    private long hiddenSince,steerUntil;
    @Nullable private LivingEntity resolvingWeaponHit;

    public OutlandsChimera(EntityType<? extends Monster> type, Level level){super(type,level);xpReward=75;setPersistenceRequired();}
    public static AttributeSupplier.Builder attributes(){return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,1200)
            .add(Attributes.FOLLOW_RANGE,56).add(Attributes.MOVEMENT_SPEED,.22).add(Attributes.ARMOR,16)
            .add(Attributes.ARMOR_TOUGHNESS,4).add(Attributes.KNOCKBACK_RESISTANCE,.9);}
    @Override public double getAttributeValue(Attribute attr){
        double value=super.getAttributeValue(attr);
        // Vanilla clamps generic.max_health to 1024. Extend only this entity's health getter,
        // retaining the normal base/modifier order, NBT and attribute sync (no global mutation).
        if(attr!=Attributes.MAX_HEALTH || !(attr instanceof RangedAttribute ranged) || value<ranged.getMaxValue() || ranged.getMaxValue()>=1200)return value;
        AttributeInstance a=getAttribute(attr);if(a==null)return value;
        double base=a.getBaseValue();for(var mod:a.getModifiers(AttributeModifier.Operation.ADDITION))base+=mod.getAmount();
        double total=base;for(var mod:a.getModifiers(AttributeModifier.Operation.MULTIPLY_BASE))total+=base*mod.getAmount();
        for(var mod:a.getModifiers(AttributeModifier.Operation.MULTIPLY_TOTAL))total*=1+mod.getAmount();
        return Math.min(1200,total);
    }
    @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(SIDESTEP,false);entityData.define(HIT_CUE,0L);entityData.define(ACTION,0);entityData.define(START,0L);
        entityData.define(FOOT,-1);entityData.define(FOOT_START,0L);entityData.define(IN_BATTLE,false);
        entityData.define(PUSH_X,0);entityData.define(PUSH_Z,0);entityData.define(PIVOT_STRIDE,0f);
        entityData.define(BODY,0f);entityData.define(YAW,0f);entityData.define(PITCH,0f);entityData.define(BEAM_YAW,0f);entityData.define(BEAM_PITCH,0f);entityData.define(SHOT_REACH,0f);}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new OutlandsChimeraCombatGoal(this));
        goalSelector.addGoal(2,new OutlandsChimeraPatrolGoal(this));
        targetSelector.addGoal(0,new RetaliateGoal());
        targetSelector.addGoal(1,new NearestAttackableTargetGoal<>(this,LivingEntity.class,5,true,false,this::proactiveTarget){
            @Override public boolean canContinueToUse(){LivingEntity e=OutlandsChimera.this.getTarget();return proactiveTarget(e) && keepSightLock(e);}
            @Override public void start(){hiddenTarget=-1;super.start();}
        });
    }
    /** A physical hit may catch a bystander; aiming and retaliation must still use their narrower predicates. */
    public boolean canHitWithWeapon(@Nullable LivingEntity e){
        return e!=null && e!=this && e.level()==level() && e.isAlive() && !e.isSpectator() && !e.isInvulnerable()
                && !(e instanceof Player p && p.getAbilities().invulnerable) && !isAlliedTo(e) && canAttack(e);
    }
    static boolean playerForce(LivingEntity e){return e instanceof Player || e instanceof IOwned owned && owned.getMasterOwner() instanceof Player;}
    private boolean proactiveTarget(@Nullable LivingEntity e){return canHitWithWeapon(e) && playerForce(e);}
    public boolean enemy(@Nullable LivingEntity e){return canHitWithWeapon(e) && (e.getId()==assailantId && e==getTarget() || playerForce(e));}

    // Acquisition still uses FOLLOW_RANGE. Distance alone is not a reason to drop an already visible opponent.
    private boolean keepSightLock(LivingEntity e){
        if(getSensing().hasLineOfSight(e)){hiddenTarget=-1;return true;}
        long now=level().getGameTime();
        if(hiddenTarget!=e.getId()){hiddenTarget=e.getId();hiddenSince=now;}
        return now-hiddenSince<=OutlandsChimeraCombatGoal.SIGHT_GRACE+Action.SEARCH.duration;
    }
    @Override public boolean hasLineOfSight(Entity e){
        return e.level()==level() && terrain.trace(this,getEyePosition(),e.getEyePosition()).getType()==HitResult.Type.MISS;
    }
    public WeaponSight weaponSight(){return terrain;}
    public float shotReach(){return entityData.get(SHOT_REACH);}
    void setShotReach(double reach){entityData.set(SHOT_REACH,(float)reach);}
    void clearWeaponTrace(){setShotReach(0);entityData.set(BEAM_YAW,0f);entityData.set(BEAM_PITCH,0f);}

    /** Vanilla collider shapes on already present chunks only. Unknown terrain occludes a shot; it is not an impact. */
    public static final class WeaponSight implements BlockGetter {
        private final Level world;
        private LevelChunk last;
        public WeaponSight(Level world){this.world=world;}
        private @Nullable LevelChunk chunk(BlockPos p){
            int x=p.getX()>>4,z=p.getZ()>>4;
            if(last==null || last.getPos().x!=x || last.getPos().z!=z)last=world.getChunkSource().getChunkNow(x,z);
            return last;
        }
        public boolean loaded(BlockPos p){return world.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
        @Override public BlockState getBlockState(BlockPos p){LevelChunk c=chunk(p);return c==null?Blocks.BARRIER.defaultBlockState():c.getBlockState(p);}
        @Override public FluidState getFluidState(BlockPos p){return getBlockState(p).getFluidState();}
        @Override public @Nullable BlockEntity getBlockEntity(BlockPos p){LevelChunk c=chunk(p);return c==null?null:c.getBlockEntity(p);}
        @Override public int getHeight(){return world.getHeight();}
        @Override public int getMinBuildHeight(){return world.getMinBuildHeight();}
        public BlockHitResult trace(Entity actor,Vec3 from,Vec3 to){
            try{return clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));}
            finally{last=null;}
        }
        double openRay(Entity actor,Vec3 from,Vec3 axis,double targetY){
            // Short segments avoid vanilla's endpoint epsilon growing with distance. Straight-up misses end in empty sky.
            double limit=Level.MAX_LEVEL_SIZE*3.0;
            if(axis.y>0)limit=Math.min(limit,(Math.max(world.getMaxBuildHeight(),Math.max(targetY,from.y)+16)-from.y)/axis.y);
            if(axis.y<0)limit=Math.min(limit,(Math.min(world.getMinBuildHeight(),Math.min(targetY,from.y)-16)-from.y)/axis.y);
            Vec3 at=from;
            for(double d=0;d<limit;d+=32){Vec3 next=from.add(axis.scale(Math.min(d+32,limit)));
                BlockHitResult hit=trace(actor,at,next);
                if(hit.getType()!=HitResult.Type.MISS)return from.distanceTo(hit.getLocation());
                at=next;
            }
            return limit;
        }
    }
    @Override public boolean hurt(DamageSource source,float amount){
        float health=getHealth(), absorption=getAbsorptionAmount();
        boolean hit=super.hurt(source,amount);
        if(!level().isClientSide && hit && (getHealth()<health || getAbsorptionAmount()<absorption)
                && source.getEntity() instanceof LivingEntity attacker && canHitWithWeapon(attacker))pendingAssailantId=attacker.getId();
        if(!level().isClientSide && hit && isAlive() && (getHealth()<health || getAbsorptionAmount()<absorption)){
            long now=level().getGameTime(),previous=entityData.get(HIT_CUE);
            if(previous==0 || now-(previous/2-1)>=8){
                Vec3 origin=source.getSourcePosition();
                float heading=body()*Mth.DEG_TO_RAD;
                boolean right=origin!=null && (getX()-origin.x)*Mth.cos(heading)+(getZ()-origin.z)*Mth.sin(heading)>0;
                entityData.set(HIT_CUE,(now+1)*2+(right?1:0));
            }
        }
        return hit;
    }
    boolean preparingShot(){
        Action a=action();
        return a==Action.ACQUIRE || a==Action.BRACE || a==Action.AIM && level().getGameTime()<steerUntil;
    }
    private void updateRetaliation(){
        if(pendingAssailantId==-1)return;
        // Replacing the active id mid-shot also invalidates a non-player retaliatory target in enemy().
        Action a=action();
        if((preparingShot() || a.ranged() && age(0)<a.duration) && enemy(getTarget()))return;
        int id=pendingAssailantId;
        pendingAssailantId=-1;
        if(id==assailantId)return;
        double range=getAttributeValue(Attributes.FOLLOW_RANGE);
        if(level().getEntity(id) instanceof LivingEntity attacker && canHitWithWeapon(attacker) && distanceToSqr(attacker)<=range*range)
            assailantId=id;
    }
    private final class RetaliateGoal extends TargetGoal {
        RetaliateGoal(){super(OutlandsChimera.this,true);setFlags(EnumSet.of(Flag.TARGET));}
        @Override public boolean canUse(){
            if(assailantId==-1)return false;
            double range=getFollowDistance();
            if(level().getEntity(assailantId) instanceof LivingEntity e && canHitWithWeapon(e) && distanceToSqr(e)<=range*range){
                targetMob=e;return true;
            }
            assailantId=-1;return false;
        }
        @Override public void start(){hiddenTarget=-1;setTarget(targetMob);super.start();}
        @Override public boolean canContinueToUse(){return targetMob!=null && targetMob==getTarget() && targetMob.getId()==assailantId
                && canHitWithWeapon(targetMob) && keepSightLock(targetMob);}
        @Override public void stop(){if(targetMob!=null && targetMob.getId()==assailantId)assailantId=-1;super.stop();}
    }

    public static float heavyDamage(LivingEntity victim,float peak,float healthFraction,double falloff){
        return (float)((peak+Math.min(24f,victim.getMaxHealth()*healthFraction))*falloff);
    }
    /** Keep the original damage source and i-frames; only a paid hit may apply this weapon's impulse. */
    public boolean weaponHit(LivingEntity victim,DamageSource source,float damage,double strength,double dx,double dz){
        if(level().isClientSide || !canHitWithWeapon(victim))return false;
        float health=victim.getHealth(), absorption=victim.getAbsorptionAmount();
        LivingEntity previous=resolvingWeaponHit;
        resolvingWeaponHit=victim;
        boolean hit;
        try{hit=victim.hurt(source,damage);}finally{resolvingWeaponHit=previous;}
        if(!hit || !(victim.getHealth()<health || victim.getAbsorptionAmount()<absorption))return false;
        if(strength>0){
            if(dx*dx+dz*dz<1.e-8){dx=victim.getX()-getX();dz=victim.getZ()-getZ();}
            if(dx*dx+dz*dz<1.e-8){dx=-Mth.sin(body()*Mth.DEG_TO_RAD);dz=Mth.cos(body()*Mth.DEG_TO_RAD);}
            Vec3 before=victim.getDeltaMovement();
            victim.knockback(strength,-dx,-dz);
            if(victim instanceof ServerPlayer && !before.equals(victim.getDeltaMovement()))victim.hurtMarked=true;
        }
        return true;
    }
    @Mod.EventBusSubscriber(modid=goety_outlands.MOD_ID)
    public static final class WeaponImpulse {
        // LivingDamageEvent is after armor, effects and absorption; don't consume or restore any of those twice.
        @SubscribeEvent(priority=EventPriority.LOWEST)
        public static void limitBossDamage(LivingDamageEvent event){
            float hp=event.getAmount();
            if(hp<=60 || !(event.getEntity() instanceof OutlandsChimera boss) || boss.level().isClientSide
                    || event.getSource().is(DamageTypes.GENERIC_KILL) || event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD))return;
            event.setAmount(Math.min(120,60+(hp-60)*.25f));
        }
        // LivingEntity.hurt adds a separate 0.4 push from the shooter, even on fully shielded hits.
        @SubscribeEvent(priority=EventPriority.HIGHEST)
        public static void replaceVanillaPush(LivingKnockBackEvent event){
            LivingEntity victim=event.getEntity();
            if(event.getOriginalStrength()==.4f && victim.getLastHurtByMob() instanceof OutlandsChimera boss
                    && boss.resolvingWeaponHit==victim)event.setCanceled(true);
        }
    }
    public Action action(){return ACTIONS[entityData.get(ACTION)];}
    public long actionStartTick(){return entityData.get(START);}
    public boolean isInBattle(){return entityData.get(IN_BATTLE);}
    public float age(float partial){return (level().getGameTime()-actionStartTick())+partial;}
    // Per-instance playback cursor, intentionally neither synced nor saved. No client sound classes on the server.
    public boolean changeClientSoundWindow(long window){
        if(clientSoundWindow==window)return false;
        clientSoundWindow=window;return true;
    }
    void sidestep(boolean moving){entityData.set(SIDESTEP,moving);}
    void startSlamWave(Vec3 at,boolean big){slamWave=new OutlandsChimeraSlamWave(at,big,level().getGameTime());}
    public Vec3 soundOffset(String socket){return firingPose().socket(socket);}
    void soundAt(SoundEvent sound,Vec3 at,float volume){
        if(!isSilent() && level() instanceof net.minecraft.server.level.ServerLevel server)
            server.playSound(null,at.x,at.y,at.z,sound,SoundSource.HOSTILE,volume,1f);
    }
    private float elapsed(Action action,long start,float partial){
        return clipAge(action,level().getGameTime()-start)+partial;
    }
    private static float clipAge(Action action,long ticks){
        if(action==Action.IDLE)return Math.floorMod(ticks,173L);
        return action==Action.AIM || action==Action.TURN_AIM ? Math.floorMod(ticks,96L) : Math.max(0,ticks);
    }
    @Nullable public Action footAction(){int id=entityData.get(FOOT);return id<0?null:ACTIONS[id];}
    public float footAge(float partial){return (level().getGameTime()-entityData.get(FOOT_START))+partial;}
    void plant(Action foot){entityData.set(FOOT_START,level().getGameTime());entityData.set(FOOT,foot.ordinal());}
    void liftPlant(){entityData.set(FOOT,-1);}
    void begin(Action action){
        // Only the final alignment after bracing gets a short grace period, not an indefinite idle aim.
        steerUntil=action==Action.AIM && action()==Action.BRACE ? level().getGameTime()+10 : 0;
        entityData.set(ACTION,action.ordinal());
        entityData.set(START,action.footImpact!=null?entityData.get(FOOT_START):level().getGameTime());
    }
    void advanceWalk(boolean deployed){
        Action a=action(),start=deployed?Action.CLOSE_WALK_START:Action.WALK_START,walk=deployed?Action.CLOSE_WALK:Action.WALK;
        if(a==start){if(age(0)>=a.duration)begin(walk);}
        else if(a!=walk)begin(start);
    }
    boolean settlingWalk(){
        Action a=action();
        if(a.walking() || a.startingWalk()){begin(a.deployed?Action.CLOSE_WALK_STOP:Action.WALK_STOP);return true;}
        return a.stoppingWalk() && age(0)<a.duration;
    }
    static float gaitSpeed(Action a,float tick){
        if(!a.startingWalk() && !a.stoppingWalk())return 1;
        float t=Mth.clamp(a.startingWalk()?(tick-6)/11f:tick/8.45f,0,1);
        float ramp=t*t*(3-2*t);
        return a.startingWalk()?ramp:1-ramp;
    }
    float body(){return entityData.get(BODY);} float yaw(){return entityData.get(YAW);} float pitch(){return entityData.get(PITCH);}
    void chassis(float v){entityData.set(BODY,Mth.wrapDegrees(v));setYRot(v);yBodyRot=v;}
    void aim(float yaw,float pitch){entityData.set(YAW,Mth.wrapDegrees(yaw));entityData.set(PITCH,Mth.clamp(pitch,OutlandsChimeraRig.MAIN_UP,OutlandsChimeraRig.GUN_DOWN));}
    public OutlandsChimeraRig.Pose pose(OutlandsChimeraRig.Pose frame,float partial){
        Action action=action();long start=entityData.get(START);
        if(action!=visualAction || start!=visualStart){
            // Blend directly from the outgoing pose at interruption/recovery, including two consecutive casts of the same move.
            blendFrom=visualAction;
            blendFromAge=blendFrom==null?0:blendFrom.walking()?walkPhase:clipAge(blendFrom,start-visualStart);
            visualAction=action;visualStart=start;
        }
        float walkAge=walkPhase+partial*walkIncrement;
        float stride=Mth.lerp(partial,oldStrideMix,strideMix);
        float direction=Mth.rotLerp(partial,oldGaitAngle,gaitAngle);
        float pivotAge=Mth.lerp(partial,oldPivotPhase,pivotPhase),pivot=Mth.lerp(partial,oldPivotMix,pivotMix);
        float pushed=Mth.lerp(partial,oldPushMix,pushMix);
        if(pushed>stride && acceptsPushStride(action)){
            walkAge=pushPhase+partial*pushAdvance;stride=pushed;direction=Mth.rotLerp(partial,oldPushAngle,pushAngle);
        }
        float age=action.walking()?walkAge:elapsed(action,start,partial);
        float weight=Mth.clamp(((level().getGameTime()-start)+partial)/4f,0f,1f);
        if(weight>=1f)blendFrom=null;
        weight=weight*weight*(3-2*weight);
        float bodyAt=Mth.rotLerp(partial,oldBody,body()),yawAt=Mth.rotLerp(partial,oldYaw,yaw()),pitchAt=Mth.lerp(partial,oldPitch,pitch());
        if(isDeadOrDying()){
            if(finalAction==null){
                finalAction=action;finalAge=action.walking()?walkAge:Math.max(0,age-deathTime);
                finalBody=bodyAt;finalYaw=yawAt;finalPitch=pitchAt;finalWalkAge=walkAge;finalStrideMix=stride;finalGaitAngle=direction;
                finalPivotPhase=pivotAge;finalPivotMix=pivot;
                finalFoot=footAction();finalFootAge=finalFoot==null?0:Math.max(0,footAge(partial)-deathTime);
            }
            return frame.sampleVisual(finalAction,finalAge,finalBody,finalYaw,finalPitch,null,0,1,-1,false,(deathTime+partial)*.05f,finalWalkAge,finalStrideMix,finalGaitAngle,finalFoot,finalFootAge,finalPivotPhase,finalPivotMix);
        }
        finalAction=null;
        long cue=entityData.get(HIT_CUE);
        float hitAge=cue==0?-1:((level().getGameTime()-(cue/2-1))+partial)*.05f;
        if(hitAge>.38f)hitAge=-1;
        Action foot=footAction();
        return frame.sampleVisual(action,age,bodyAt,yawAt,pitchAt,blendFrom,blendFromAge,weight,hitAge,(cue&1)!=0,-1,walkAge,stride,direction,foot,foot==null?0:footAge(partial),pivotAge,pivot);
    }
    OutlandsChimeraRig.Pose firingPose(){
        Action current=action();
        float age=current.walking() ? walkPhase+walkIncrement : elapsed(current,entityData.get(START),0);
        Action foot=footAction();
        return sockets.sampleVisual(current,age,body(),yaw(),pitch(),null,0,1,-1,false,-1,0,0,gaitAngle,foot,foot==null?0:footAge(0),pivotPhase,pivotMix);
    }
    void lockBeam(Vec3 dir){entityData.set(BEAM_YAW,bearing(dir));entityData.set(BEAM_PITCH,elevation(dir));}
    public Vec3 beamDirection(){return Vec3.directionFromRotation(entityData.get(BEAM_PITCH),entityData.get(BEAM_YAW));}
    private boolean acceptsPushStride(Action a){
        return !a.gait() && !(a.mobileMount() && entityData.get(SIDESTEP)) && footAction()==null && a.footImpact==null && a!=Action.QUAD;
    }
    @Override public void move(MoverType type,Vec3 motion){
        double x=getX(),y=getY(),z=getZ();boolean grounded=onGround();
        super.move(type,motion);
        if(level().isClientSide)return;
        double dx=getX()-x,dz=getZ()-z;
        // A purely horizontal piston move can clear onGround even when the feet never left the floor.
        if(dx*dx+dz*dz<.002*.002 || !(onGround() || grounded && getY()==y) || noPhysics || isPassenger() || isInWater()
                || !isAlive() || !acceptsPushStride(action()))return;
        int qx=(int)Math.round(dx*PUSH_UNITS),qz=(int)Math.round(dz*PUSH_UNITS);
        if(qx!=0)entityData.set(PUSH_X,entityData.get(PUSH_X)+qx);
        if(qz!=0)entityData.set(PUSH_Z,entityData.get(PUSH_Z)+qz);
    }
    private void tickPushStride(Action a){
        int x=entityData.get(PUSH_X),z=entityData.get(PUSH_Z);
        int dx=x-lastPushX,dz=z-lastPushZ;lastPushX=x;lastPushZ=z;
        if(!havePushSample){havePushSample=true;return;} // Joining observers must not replay the boss's old travel.
        pushPhase=Mth.positiveModulo(pushPhase+pushAdvance,19.2f);pushAdvance=0;
        oldPushMix=pushMix;oldPushAngle=pushAngle;
        if((dx!=0 || dz!=0) && isAlive() && acceptsPushStride(a)){
            float heading=OutlandsChimeraRig.travelAngle(dx,dz,body());
            if(pushMix==0)oldPushAngle=pushAngle=heading;
            else pushAngle=Mth.approachDegrees(pushAngle,heading,45);
            pushAdvance=OutlandsChimeraRig.walkAdvance(Math.min(1.5,Math.hypot(dx,dz)/PUSH_UNITS),pushAngle);
        }
        pushMix=Mth.approach(pushMix,pushAdvance>0?1f:0f,.25f);
    }
    private void tickPivotStride(Action a,double distance){
        float heading=body();
        if(!level().isClientSide){
            float delta=Mth.wrapDegrees(heading-oldBody),stamp=0;
            if(a.pivoting() && isAlive() && onGround() && !isInWater() && footAction()==null && distance<.002
                    && Math.abs(delta)>.001f && Math.abs(delta)<=3f){
                float phase=Mth.positiveModulo(pivotPhase+Math.abs(delta)*19.2f/OutlandsChimeraRig.PIVOT_ARC,19.2f);
                stamp=Math.copySign(1f+phase,delta);
            }
            if(stamp!=entityData.get(PIVOT_STRIDE))entityData.set(PIVOT_STRIDE,stamp);
        }else if(a.pivoting() && Math.abs(Mth.wrapDegrees(heading-lastObservedBody))<=12){
            // The heading packet can arrive before this tick; interpolate from the preceding observed heading.
            oldBody=lastObservedBody;
        }
        lastObservedBody=heading;
        float stamp=entityData.get(PIVOT_STRIDE);oldPivotPhase=pivotPhase;oldPivotMix=pivotMix;
        if(stamp!=0){
            pivotPhase=Math.abs(stamp)-1;
            float advance=Mth.positiveModulo(pivotPhase-oldPivotPhase,19.2f);
            // Join/catch-up must not replay a whole stride in a frame. Unwrap normal cycle crossings.
            oldPivotPhase=advance<=9.6f?pivotPhase-advance:pivotPhase;
        }
        // At a reversal pass through the supported stance rather than switching six swinging legs in one frame.
        pivotMix=Mth.approach(pivotMix,Math.signum(stamp),.25f);
    }
    @Override public void tick(){
        double beforeX=getX(),beforeZ=getZ();
        walkPhase=Mth.positiveModulo(walkPhase+walkIncrement,19.2f);
        oldBody=body();oldYaw=yaw();oldPitch=pitch();oldStrideMix=strideMix;oldGaitAngle=gaitAngle;
        if(!level().isClientSide){
            if(tickCount==0 && action()==Action.IDLE){chassis(getYRot());aim(body(),0);}
            updateRetaliation();
        }
        super.tick();
        double distance=Math.hypot(getX()-beforeX,getZ()-beforeZ);
        Action a=action();boolean broadside=a.mobileMount() && entityData.get(SIDESTEP) && onGround();
        if(a.walking() && lastGaitAction!=a)walkPhase=0;
        lastGaitAction=a;
        // Folded navigation turns into its path. A deployed chassis keeps its facing while stepping around a target.
        if(!level().isClientSide && a.gait() && !a.deployed && distance>.002)entityData.set(BODY,getYRot());
        boolean moving=(a.walking() || broadside) && isAlive() && distance>=.002 && distance<=1.5;
        if(moving){
            float heading=OutlandsChimeraRig.travelAngle(getX()-beforeX,getZ()-beforeZ,body());
            if(!hadStride)oldGaitAngle=gaitAngle=heading;
            else gaitAngle=Mth.approachDegrees(gaitAngle,heading,45);
        }
        hadStride=moving;
        walkIncrement=moving?OutlandsChimeraRig.walkAdvance(distance,gaitAngle):0;
        strideMix=Mth.approach(strideMix,broadside && walkIncrement>0?1:0,.25f);
        tickPivotStride(a,distance);
        if(level().isClientSide)tickPushStride(a);
        if(level() instanceof ServerLevel server){
            if(slamWave!=null && !slamWave.advance(server,this))slamWave=null;
            if(onGround() && isAlive() && !isInWater() && footLanded())soundAt(ModSounds.STEP.get(),position(),.8f);
            entityData.set(IN_BATTLE,isAlive() && !isNoAi() && enemy(getTarget()));
            bar.setProgress(getHealth()/getMaxHealth());
        }
    }
    @Override protected MovementEmission getMovementEmission(){
        // Replace the block step sound but retain vanilla movement game events (e.g. sculk sensors).
        return onGround() && !isInWater()?MovementEmission.EVENTS:super.getMovementEmission();
    }
    private boolean footLanded(){
        Action a=action();
        // The two support tripods land at .40 and .88 s of the .96 s authored gait, once per group.
        if(a.walking() || a.mobileMount() && entityData.get(SIDESTEP))return tripodLanded(walkPhase,walkPhase+walkIncrement);
        return a.pivoting() && Math.abs(pivotMix)>=.5f && tripodLanded(oldPivotPhase,pivotPhase);
    }
    private static boolean tripodLanded(float before,float after){
        return Mth.floor((before-8f)/9.6f)!=Mth.floor((after-8f)/9.6f);
    }
    @Override public void startSeenByPlayer(ServerPlayer p){super.startSeenByPlayer(p);bar.setProgress(getHealth()/getMaxHealth());bar.addPlayer(p);}
    @Override public void stopSeenByPlayer(ServerPlayer p){super.stopSeenByPlayer(p);bar.removePlayer(p);}
    @Override public void setCustomName(@Nullable Component name){super.setCustomName(name);if(bar!=null)bar.setName(getDisplayName());}
    @Override public void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);long t=level().getGameTime();
        tag.putInt("GunCD",(int)Math.max(0,gunReady-t));tag.putInt("LaserCD",(int)Math.max(0,laserReady-t));
        tag.putInt("ArmCD",(int)Math.max(0,armReady-t));tag.putInt("QuadCD",(int)Math.max(0,quadReady-t));
        tag.putInt("MissileCD",(int)Math.max(0,missileReady-t));
        tag.putBoolean("EncounterStarted",encounterStarted);tag.putBoolean("StartedCombat",startedCombat);}
    @Override public void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);long t=level().getGameTime();
        gunReady=t+Mth.clamp(tag.getInt("GunCD"),0,OutlandsChimeraCombatGoal.GUN_CD);
        laserReady=t+Mth.clamp(tag.getInt("LaserCD"),0,OutlandsChimeraCombatGoal.LASER_CD);
        missileReady=t+Mth.clamp(tag.getInt("MissileCD"),0,OutlandsChimeraCombatGoal.MISSILE_CD);
        armReady=t+Mth.clamp(tag.getInt("ArmCD"),0,OutlandsChimeraCombatGoal.ARM_CD);quadReady=t+Mth.clamp(tag.getInt("QuadCD"),0,OutlandsChimeraCombatGoal.QUAD_CD);
        startedCombat=tag.getBoolean("StartedCombat");encounterStarted=tag.contains("EncounterStarted")?tag.getBoolean("EncounterStarted"):startedCombat;
        bar.setName(getDisplayName());}
    static float bearing(Vec3 d){return (float)Math.toDegrees(Math.atan2(-d.x,d.z));}
    static float elevation(Vec3 d){return (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance()));}
}
