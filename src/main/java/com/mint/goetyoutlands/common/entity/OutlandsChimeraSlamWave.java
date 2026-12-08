package com.mint.goetyoutlands.common.entity;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The bright crest in wave_0..42, not the transparent edge of the 112-pixel sprite. */
public final class OutlandsChimeraSlamWave {
    private static final byte[] CREST_PX={6,8,10,12,13,15,17,19,20,22,23,25,26,28,29,30,32,33,34,35,36,38,
            38,39,40,41,42,43,44,45,45,46,47,47,47,48,49,49,49,50,50,50,50};
    public static final int FRAMES=CREST_PX.length, LIFETIME=(FRAMES*2+4)/5;
    public static final float FOOT_HALF_SIZE=9.625f, QUAD_HALF_SIZE=15.4515625f;
    public static int frame(float ticks){return Mth.clamp((int)(ticks*2.5f),0,FRAMES-1);}
    public static double radius(boolean big,int frame){return (big?QUAD_HALF_SIZE:FOOT_HALF_SIZE)*(CREST_PX[frame]/56.0);}

    private static final EntityTypeTest<Entity,LivingEntity> LIVING=EntityTypeTest.forClass(LivingEntity.class);
    private final Vec3 at,rayStart;
    private final boolean big;
    private final long start;
    private final AABB area;
    private final List<LivingEntity> candidates=new ArrayList<>();
    private final IntOpenHashSet struck=new IntOpenHashSet();
    private double previous;

    OutlandsChimeraSlamWave(Vec3 at,boolean big,long now){
        this.at=at;this.big=big;start=now;rayStart=at.add(0,.25,0);
        double end=radius(big,FRAMES-1)+1.e-6;
        area=new AABB(at,at).inflate(end,2.25,end);
    }
    // The fixed ground origin and per-cast hit set outlive target/pose changes, not the entity or the save.
    boolean advance(ServerLevel level,OutlandsChimera boss){
        long age=level.getGameTime()-start;
        if(age<0 || age>=LIFETIME || !boss.isAlive())return false;
        double front=radius(big,frame(age));
        level.getEntities(LIVING,area,LivingEntity::isAlive,candidates);
        for(int i=0;i<candidates.size();i++){
            LivingEntity e=candidates.get(i);
            if(struck.contains(e.getId()) || !boss.canHitWithWeapon(e))continue;
            AABB b=e.getBoundingBox();
            double dx=Mth.clamp(at.x,b.minX,b.maxX)-at.x,dz=Mth.clamp(at.z,b.minZ,b.maxZ)-at.z;
            double near=dx*dx+dz*dz;
            if(near>front*front)continue;
            double fx=Math.max(Math.abs(b.minX-at.x),Math.abs(b.maxX-at.x)),fz=Math.max(Math.abs(b.minZ-at.z),Math.abs(b.maxZ-at.z));
            if(fx*fx+fz*fz<previous*previous)continue; // Entering the already-swept interior isn't another hit.
            if(level.clip(new ClipContext(rayStart,b.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,boss)).getType()!=HitResult.Type.MISS)continue;
            struck.add(e.getId()); // Even a shield or an i-frame consumes this crossing.
            double falloff=big?1-(16.0/28)*Mth.clamp((Math.sqrt(near)-3)/5,0,1):1;
            float amount=OutlandsChimera.heavyDamage(e,big?28:20,big?.05f:.03f,falloff);
            boss.weaponHit(e,boss.damageSources().mobAttack(boss),amount,big?1.55:1.05,e.getX()-at.x,e.getZ()-at.z);
        }
        candidates.clear();previous=front;
        return age+1<LIFETIME;
    }
}
