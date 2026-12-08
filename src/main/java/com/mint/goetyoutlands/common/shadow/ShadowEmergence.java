package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.api.entities.ally.IServant;
import com.mint.goetyoutlands.Register.ModEntities;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** Noncombat visual tracker. Only a forward entrance may release a fighter. */
@ApiStatus.Internal
public final class ShadowEmergence extends Entity implements IEntityAdditionalSpawnData {
    public static final int SURFACE = 36, DURATION = 42;
    private long started;
    private ResourceLocation type;
    private ShadowSnapshot outfit;
    private int actorId;
    private UUID actorUuid;
    private float width, height;
    private int reverseFrom = -1, modelAge;
    private float bodyYaw, headYaw;
    @Nullable private LivingEntity figure;
    private boolean triedPreview;

    public ShadowEmergence(EntityType<? extends ShadowEmergence> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    private static ShadowEmergence atFeet(LivingEntity actor, ResourceLocation type, ShadowSnapshot outfit) {
        ShadowEmergence gate = new ShadowEmergence(ModEntities.SHADOW_EMERGENCE.get(), actor.level());
        gate.moveTo(actor.getX(), actor.getY(), actor.getZ(), actor.getYRot(), actor.getXRot());
        gate.started = gate.level().getGameTime();
        gate.type = type;
        gate.outfit = outfit;
        gate.actorId = actor.getId();
        gate.actorUuid = actor.getUUID();
        gate.width = actor.getBbWidth();
        gate.height = actor.getBbHeight();
        gate.bodyYaw = actor.yBodyRot;
        gate.headYaw = actor.yHeadRot;
        return gate;
    }

    static ShadowEmergence begin(LivingEntity actor, ResourceLocation type, ShadowSnapshot outfit) {
        ShadowEmergence gate = atFeet(actor, type, outfit);
        gate.figure = actor;
        return gate;
    }

    static ShadowEmergence withdraw(LivingEntity fighter, ShadowSnapshot initialOutfit) {
        ShadowSnapshot current = ShadowSnapshot.capture(fighter);
        ShadowEmergence exit = atFeet(fighter, EntityType.getKey(fighter.getType()), current != null ? current : initialOutfit);
        exit.reverseFrom = DURATION - 1;
        exit.modelAge = fighter.tickCount;
        return exit; // No server-side figure, AI, collision or admission slot.
    }

    @Nullable ShadowEmergence foldEntrance() {
        int reached = Mth.clamp((int)age(0), 0, SURFACE);
        if (figure == null || reached == 0 || reverseFrom >= 0) return null;
        ShadowEmergence exit = atFeet(figure, type, outfit);
        exit.reverseFrom = reached; // Never flash the whole model if only its head had surfaced.
        exit.modelAge = reached;
        return exit;
    }

    @Nullable LivingEntity release() {
        if (reverseFrom >= 0 || level().isClientSide) return null;
        LivingEntity result = figure;
        figure = null;
        return result;
    }

    public float age(float partialTick) { return (float)(level().getGameTime() - started) + partialTick; }
    public int duration() { return reverseFrom < 0 ? DURATION : reverseFrom + 1; }
    public float modelPhase(float age) { return reverseFrom < 0 ? age : Math.max(0, reverseFrom - age); }
    public int atlasFrame(float age) {
        int elapsed = Mth.floor(age);
        return reverseFrom < 0 ? elapsed : reverseFrom - elapsed;
    }
    public float figureWidth() { return width; }
    public float figureHeight() { return height; }

    @Nullable public LivingEntity preview() {
        if (!level().isClientSide || outfit == null || type == null) return null;
        Entity arrived = level().getEntity(actorId);
        if (arrived != null && arrived.getUUID().equals(actorUuid)) return null;
        if (!triedPreview) {
            triedPreview = true;
            figure = outfit.create(level(), type, getX(), getY(), getZ(), getYRot());
            if (figure instanceof IServant servant) servant.setHostile(false);
            if (figure != null && reverseFrom >= 0) {
                figure.yBodyRotO = figure.yBodyRot = bodyYaw;
                figure.yHeadRotO = figure.yHeadRot = headYaw;
                figure.setXRot(getXRot());
                figure.xRotO = figure.getXRot();
            }
        }
        if (figure != null) figure.tickCount = modelAge + Math.max(0, (int)age(0));
        return figure;
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && level().getGameTime() - started >= duration()) discard();
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 160.0 * 160.0; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(Math.max(2, width + height * 1.6)); }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
    @Override public void writeSpawnData(FriendlyByteBuf buf) {
        buf.writeLong(started);
        buf.writeResourceLocation(type).writeVarInt(actorId).writeUUID(actorUuid);
        buf.writeFloat(width).writeFloat(height);
        buf.writeNbt(outfit.save());
        // Forward entrances keep their original payload. Late trackers resume either direction from started.
        if (reverseFrom >= 0) {
            buf.writeByte(reverseFrom);
            buf.writeVarInt(modelAge);
            buf.writeFloat(bodyYaw).writeFloat(headYaw);
        }
    }
    @Override public void readSpawnData(FriendlyByteBuf buf) {
        started = buf.readLong();
        type = buf.readResourceLocation();
        actorId = buf.readVarInt();
        actorUuid = buf.readUUID();
        width = buf.readFloat(); height = buf.readFloat();
        CompoundTag tag = buf.readNbt();
        outfit = tag == null ? null : ShadowSnapshot.read(tag);
        if (buf.isReadable()) {
            reverseFrom = Mth.clamp(buf.readByte(), 0, DURATION - 1);
            modelAge = buf.readVarInt();
            bodyYaw = buf.readFloat(); headYaw = buf.readFloat();
        }
    }
    @Override protected void defineSynchedData() {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
