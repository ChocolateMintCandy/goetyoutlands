package com.mint.goetyoutlands.common.entity.projectile;

import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModParticles;
import com.mint.goetyoutlands.common.entity.OutlandsChimera;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;

public final class OutlandsChimeraEnergyBolt extends Projectile {
    private double skyFloor,skyCeiling;
    public OutlandsChimeraEnergyBolt(EntityType<? extends OutlandsChimeraEnergyBolt> type,Level level){super(type,level);skyFloor=level.getMinBuildHeight()-16;skyCeiling=level.getMaxBuildHeight()+16;}
    public OutlandsChimeraEnergyBolt(ServerLevel level,OutlandsChimera shooter,Vec3 muzzle,Vec3 direction){
        this(level,shooter,muzzle,direction,shooter.getTarget());}
    public OutlandsChimeraEnergyBolt(ServerLevel level,OutlandsChimera shooter,Vec3 muzzle,Vec3 direction,LivingEntity aim){
        this(ModEntities.OUTLANDS_CHIMERA_BOLT.get(),level);setOwner(shooter);setPos(muzzle);setDeltaMovement(direction.scale(1.2));
        double targetY=aim==null?muzzle.y:aim.getEyeY();skyFloor=Math.min(skyFloor,Math.min(muzzle.y,targetY)-16);skyCeiling=Math.max(skyCeiling,Math.max(muzzle.y,targetY)+16);}
    @Override protected void defineSynchedData(){}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public void tick(){super.tick();Vec3 v=getDeltaMovement();
        if(!level().isClientSide){if(!(getOwner() instanceof OutlandsChimera boss) || !(v.lengthSqr()>1.e-10) || getY()<skyFloor || getY()>skyCeiling){discard();return;}
            HitResult hit=ChimeraImpact.ENERGY.firstContact(this,position(),position().add(v),boss,boss.weaponSight());
            if(hit instanceof BlockHitResult b && !boss.weaponSight().loaded(b.getBlockPos())){discard();return;}
            if(hit.getType()!=HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this,hit)){setPos(hit.getLocation());impact((ServerLevel)level(),boss,hit);discard();return;}}
        setPos(position().add(v));}
    private void impact(ServerLevel level,OutlandsChimera boss,HitResult hit){Vec3 p=hit.getLocation();
        ChimeraImpact.ENERGY.damage(level,this,boss,hit);
        // Keep the display point just outside a block face: the client's downward projection must not start inside a floating wall.
        Vec3 fx=hit instanceof BlockHitResult b?p.add(Vec3.atLowerCornerOf(b.getDirection().getNormal()).scale(.002)):p;
        level.sendParticles(ModParticles.MECH_ENERGY_IMPACT.get(),fx.x,fx.y,fx.z,1,0,0,0,0);}
    @Override protected void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);tag.putDouble("SkyFloor",skyFloor);tag.putDouble("SkyCeiling",skyCeiling);}
    @Override protected void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);if(tag.contains("SkyFloor"))skyFloor=tag.getDouble("SkyFloor");if(tag.contains("SkyCeiling"))skyCeiling=tag.getDouble("SkyCeiling");}
}

/** Both projectiles settle on the first actual surface, never at an entity's feet or a preview mark. */
enum ChimeraImpact {
    ENERGY(3,6), MISSILE(2.5,4);
    final double radius,peak;
    ChimeraImpact(double radius,double peak){this.radius=radius;this.peak=peak;}
    HitResult firstContact(Projectile shot,Vec3 from,Vec3 to,Entity owner,OutlandsChimera.WeaponSight terrain){
        Level level=shot.level();HitResult hit=terrain.trace(shot,from,to);
        Vec3 end=hit.getType()==HitResult.Type.MISS?to:hit.getLocation();double best=hit.getType()==HitResult.Type.MISS?Double.MAX_VALUE:from.distanceToSqr(end);
        for(Entity e:level.getEntities(shot,new AABB(from,end).inflate(.01),e->e!=owner && (this==MISSILE ? e.isPickable() && !e.isSpectator() : e instanceof LivingEntity l && owner instanceof OutlandsChimera b && b.canHitWithWeapon(l)))){
            AABB box=e.getBoundingBox();Vec3 at=box.contains(from)?from:box.clip(from,end).orElse(null);
            if(at!=null && from.distanceToSqr(at)<best){best=from.distanceToSqr(at);hit=new EntityHitResult(e,at);}
        }
        return hit;
    }
    void damage(ServerLevel level,Projectile shot,OutlandsChimera boss,HitResult hit){
        Vec3 at=hit.getLocation(),motion=shot.getDeltaMovement();Entity direct=hit instanceof EntityHitResult h?h.getEntity():null;
        Vec3 outside=hit instanceof BlockHitResult b?at.add(Vec3.atLowerCornerOf(b.getDirection().getNormal()).scale(.001)):at;
        var source=boss.damageSources().mobProjectile(shot,boss);
        for(LivingEntity e:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(radius+.00001),boss::canHitWithWeapon)){
            AABB box=e.getBoundingBox();double d=Math.sqrt(box.distanceToSqr(at));
            if(d>radius || boss.weaponSight().trace(shot,outside,box.getCenter()).getType()!=HitResult.Type.MISS)continue;
            boolean contact=e==direct;double fraction=d/radius;
            // Contact affects only the existing impulse, never the single radial damage calculation.
            double base=peak-(peak-1)*fraction;
            float amount=this==ENERGY?OutlandsChimera.heavyDamage(e,(float)peak,.02f,base/peak):(float)base;
            boss.weaponHit(e,source,amount,contact?.65:.5*(1-.5*fraction),
                    contact?motion.x:e.getX()-at.x,contact?motion.z:e.getZ()-at.z);
        }
    }
}
