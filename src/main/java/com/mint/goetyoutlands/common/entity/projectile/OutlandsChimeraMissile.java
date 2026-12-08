package com.mint.goetyoutlands.common.entity.projectile;

import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModParticles;
import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.common.entity.OutlandsChimera;
import com.mint.goetyoutlands.common.entity.OutlandsChimeraRig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;

/** One game projectile, one immutable ground mark, one server-side contact. No live target reference. */
public final class OutlandsChimeraMissile extends Projectile implements IEntityAdditionalSpawnData {
    private Vec3 start=Vec3.ZERO,axis=Vec3.ZERO,mark=Vec3.ZERO,arcA=Vec3.ZERO,arcB=Vec3.ZERO;
    private int slot,elapsed,duration;
    private final OutlandsChimera.WeaponSight terrain=new OutlandsChimera.WeaponSight(level());

    public OutlandsChimeraMissile(EntityType<? extends OutlandsChimeraMissile> type,Level level){super(type,level);}
    public OutlandsChimeraMissile(ServerLevel level,OutlandsChimera boss,int slot,Vec3 tip,Vec3 direction,Vec3 ground){
        this(ModEntities.OUTLANDS_CHIMERA_MISSILE.get(),level);setOwner(boss);setSilent(boss.isSilent());
        init(slot,tip,direction,ground,0);setPos(tip);setDeltaMovement(point(1).subtract(tip));
    }
    private static boolean finite(Vec3 v){return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);}
    private void init(int tube,Vec3 from,Vec3 dir,Vec3 to,int age){
        duration=0;
        if(tube<0 || tube>=OutlandsChimeraRig.TUBES || !finite(from) || !finite(dir) || !finite(to) || dir.lengthSqr()<.01
                || !Level.isInSpawnableBounds(BlockPos.containing(from)) || !Level.isInSpawnableBounds(BlockPos.containing(to)))return;
        slot=tube;start=from;axis=dir.normalize();mark=to;
        // Art-directed game arc: leave the actual side tube, crest, then descend on the saved block surface.
        double span=start.distanceTo(mark),lift=Math.min(span,48);arcA=start.add(axis.scale(4+lift*.47));
        arcB=mark.add(0,Math.max(5,start.y-mark.y+3+lift*.23),0);
        duration=Math.max(19,(int)Math.ceil(13+span*.60));elapsed=Mth.clamp(age,0,duration+12);
    }
    public int tube(){return slot;}
    public boolean hasPath(){return duration>0;}
    public float renderAge(float partial){return Math.max(0,elapsed-1+partial);}
    public Vec3 point(double age){
        if(duration==0)return position();double t=Math.max(0,age/duration);
        if(t>1)return mark.add(0,(mark.y-arcB.y)*3*(t-1),0);
        double s=1-t;
        return new Vec3(blend(start.x,arcA.x,arcB.x,mark.x,s,t),blend(start.y,arcA.y,arcB.y,mark.y,s,t),blend(start.z,arcA.z,arcB.z,mark.z,s,t));
    }
    private static double blend(double a,double b,double c,double d,double s,double t){return s*s*s*a+3*s*t*(s*b+t*c)+t*t*t*d;}
    public Vec3 direction(double age){
        double t=duration==0?0:Mth.clamp(age/duration,0,1),s=1-t;
        return new Vec3(tangent(start.x,arcA.x,arcB.x,mark.x,s,t),tangent(start.y,arcA.y,arcB.y,mark.y,s,t),tangent(start.z,arcA.z,arcB.z,mark.z,s,t)).normalize();
    }
    private static double tangent(double a,double b,double c,double d,double s,double t){return (b-a)*s*s+2*(c-b)*s*t+(d-c)*t*t;}
    @Override public void tick(){
        super.tick();
        if(duration==0 || elapsed>=duration+12){if(!level().isClientSide)discard();return;}
        Vec3 from=point(elapsed),to=point(++elapsed);setDeltaMovement(to.subtract(from));
        if(level() instanceof ServerLevel level){
            HitResult hit=ChimeraImpact.MISSILE.firstContact(this,from,to,getOwner(),terrain);
            if(hit instanceof BlockHitResult b && !terrain.loaded(b.getBlockPos())){discard();return;}
            if(hit.getType()!=HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this,hit)){
                setPos(hit.getLocation());impact(level,hit);discard();return;
            }
        }
        setPos(to);
    }
    private void impact(ServerLevel level,HitResult hit){
        Vec3 p=hit.getLocation();
        var owner=getOwner();
        if(!isSilent() && (owner==null || !owner.isSilent()))
            level.playSound(null,p.x,p.y,p.z,ModSounds.MISSILE_IMPACT.get(),SoundSource.HOSTILE,.85f,1f);
        if(owner instanceof OutlandsChimera boss)ChimeraImpact.MISSILE.damage(level,this,boss,hit);
        level.sendParticles(ModParticles.MECH_MISSILE_RING.get(),p.x,p.y+.025,p.z,1,0,0,0,0);
        level.sendParticles(ModParticles.MECH_MISSILE_SHARDS.get(),p.x,p.y+.025,p.z,1,0,0,0,0);
        level.sendParticles(ModParticles.MECH_MISSILE_FLASH.get(),p.x,p.y+.025,p.z,1,0,0,0,0);
    }
    @Override protected void defineSynchedData(){}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(8);}
    private static void put(FriendlyByteBuf buf,Vec3 v){buf.writeDouble(v.x);buf.writeDouble(v.y);buf.writeDouble(v.z);}
    private static Vec3 get(FriendlyByteBuf buf){return new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble());}
    @Override public void writeSpawnData(FriendlyByteBuf buf){buf.writeVarInt(slot);buf.writeVarInt(elapsed);put(buf,start);put(buf,axis);put(buf,mark);}
    @Override public void readSpawnData(FriendlyByteBuf buf){int i=buf.readVarInt(),age=buf.readVarInt();init(i,get(buf),get(buf),get(buf),age);}
    private static void put(CompoundTag tag,String key,Vec3 v){tag.putDouble(key+"X",v.x);tag.putDouble(key+"Y",v.y);tag.putDouble(key+"Z",v.z);}
    private static Vec3 get(CompoundTag tag,String key){return new Vec3(tag.getDouble(key+"X"),tag.getDouble(key+"Y"),tag.getDouble(key+"Z"));}
    @Override protected void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);tag.putInt("Tube",slot);tag.putInt("FlightAge",elapsed);
        if(duration!=0){put(tag,"Launch",start);put(tag,"Axis",axis);put(tag,"Mark",mark);}}
    @Override protected void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);
        init(tag.getInt("Tube"),get(tag,"Launch"),get(tag,"Axis"),get(tag,"Mark"),tag.getInt("FlightAge"));}
}
