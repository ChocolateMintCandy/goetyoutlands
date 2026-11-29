package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.common.entities.ally.undead.skeleton.VanguardServant;
import com.Polarice3.Goety.config.AttributesConfig;
import com.Polarice3.Goety.utils.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public final class RunicVanguardServant extends VanguardServant {
    private static final String ATTUNEMENT_TAG = "RunicAttunement";
    private static final EntityDataAccessor<String> ATTUNEMENT =
            SynchedEntityData.defineId(RunicVanguardServant.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<CompoundTag> THRUST =
            SynchedEntityData.defineId(RunicVanguardServant.class, EntityDataSerializers.COMPOUND_TAG);
    public static final int IMPACT_TICK = 8;
    private static final int COOLDOWN = 160, EARTH_COOLDOWN = 240;
    private long nextThrust;
    @Nullable private Thrust thrust;

    // One snapshot at windup and one at impact, not a stream of positions or animation ticks.
    public record Thrust(long start, Vec3 origin, Vec3 direction, float yaw, double reach) { }

    public RunicVanguardServant(EntityType<? extends RunicVanguardServant> type, Level level) {
        super(type, level);
    }

    private static double maxHealth() { return AttributesConfig.VanguardServantHealth.get() + 4.0D; }
    private static double armor() { return AttributesConfig.VanguardServantArmor.get() + 2.0D; }

    public static AttributeSupplier.Builder setCustomAttributes() {
        return VanguardServant.setCustomAttributes().add(Attributes.MAX_HEALTH, maxHealth()).add(Attributes.ARMOR, armor());
    }

    @Override
    public void setConfigurableAttributes() {
        super.setConfigurableAttributes();
        MobUtil.setBaseAttributes(getAttribute(Attributes.MAX_HEALTH), maxHealth());
        MobUtil.setBaseAttributes(getAttribute(Attributes.ARMOR), armor());
    }

    @Override
    public EntityType<?> getVariant(@Nullable Player player, Level level, BlockPos pos) {
        return getType();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ATTUNEMENT, "none");
        entityData.define(THRUST, new CompoundTag());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3, new VanguardPiercingThrustGoal(this));
    }

    @Nullable
    public Thrust getThrust() { return thrust; }

    boolean thrustReady() { return level().getGameTime() >= nextThrust; }

    private int thrustCooldown() { return "earth".equals(getAttunement()) ? EARTH_COOLDOWN : COOLDOWN; }

    void beginThrust(Vec3 origin, Vec3 dir) {
        long now = level().getGameTime();
        nextThrust = now + thrustCooldown();
        CompoundTag data = new CompoundTag();
        data.putLong("Start", now);
        data.putDouble("X", origin.x); data.putDouble("Y", origin.y); data.putDouble("Z", origin.z);
        data.putDouble("DX", dir.x); data.putDouble("DY", dir.y); data.putDouble("DZ", dir.z);
        data.putDouble("Reach", -1);
        entityData.set(THRUST, data);
    }

    void releaseThrust(double reach) {
        CompoundTag data = entityData.get(THRUST).copy();
        data.putDouble("Reach", reach);
        entityData.set(THRUST, data);
    }

    void endThrust() {
        if (thrust != null) entityData.set(THRUST, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (THRUST.equals(key)) {
            CompoundTag data = entityData.get(THRUST);
            if (data.isEmpty()) { thrust = null; return; }
            Vec3 dir = new Vec3(data.getDouble("DX"), data.getDouble("DY"), data.getDouble("DZ"));
            thrust = new Thrust(data.getLong("Start"), new Vec3(data.getDouble("X"), data.getDouble("Y"), data.getDouble("Z")),
                    dir, (float)Math.toDegrees(Math.atan2(-dir.x, dir.z)), data.getDouble("Reach"));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (thrust == null || !isAlive()) return;
        setYRot(thrust.yaw());
        setYHeadRot(thrust.yaw());
        setYBodyRot(thrust.yaw());
        if (level().isClientSide) {
            // Replay the native clip without setting Goety's melee flag (that flag starts its damage goal).
            idleAnimationState.stop(); walkAnimationState.stop(); stayingAnimationState.stop();
            attackAnimationState.start(tickCount - (int)Math.max(0, level().getGameTime() - thrust.start()));
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = super.getBoundingBoxForCulling();
        return thrust == null || thrust.reach() < 0 ? box : box.minmax(new AABB(thrust.origin(),
                thrust.origin().add(thrust.direction().scale(thrust.reach()))).inflate(0.3));
    }

    public String getAttunement() {
        return entityData.get(ATTUNEMENT);
    }

    void setAttunement(String value) {
        entityData.set(ATTUNEMENT, switch (value) {
            case "water", "fire", "earth", "air" -> value;
            default -> "none";
        });
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(ATTUNEMENT_TAG, getAttunement());
        tag.putInt("RunicThrustCooldown", (int)Math.max(0L, nextThrust - level().getGameTime()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        endThrust(); // An interrupted thrust cannot deal damage again after a reload.
        setAttunement(tag.getString(ATTUNEMENT_TAG));
        nextThrust = level().getGameTime() + Math.max(0, Math.min(thrustCooldown(), tag.getInt("RunicThrustCooldown")));
    }
}
