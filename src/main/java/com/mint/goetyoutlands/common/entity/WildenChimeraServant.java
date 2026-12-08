package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.hollingsworth.arsnouveau.client.particle.ParticleColor;
import com.hollingsworth.arsnouveau.client.particle.ParticleUtil;
import com.hollingsworth.arsnouveau.common.entity.WildenChimera;
import com.mint.goetyoutlands.common.data.ChimeraSoulData;
import com.mint.goetyoutlands.common.data.WildenHuntData;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

public final class WildenChimeraServant extends MagicSchoolServant implements GeoEntity {
    public static final int WINGS = 1, HORNS = 2, SPIKES = 4;
    enum Action {
        IDLE("idle"), HOWL("roar"), RAM_PREP("charge_prep"), RAM("charge"), RISE("fly_rising"), DIVE("dive"), SPIKE("defending");
        final RawAnimation clip;
        Action(String clip) { this.clip = RawAnimation.begin().thenPlay(clip); }
    }
    private static final Action[] ACTIONS = Action.values();
    private static final RawAnimation RUN = RawAnimation.begin().thenPlay("run"), SWIM = RawAnimation.begin().thenPlay("swim"),
            WING_PREP = RawAnimation.begin().thenPlay("wing_charge_prep"), WING_RAM = RawAnimation.begin().thenPlay("fly_charge");
    private static final EntityDataAccessor<Integer> PARTS = SynchedEntityData.defineId(WildenChimeraServant.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(WildenChimeraServant.class, EntityDataSerializers.INT);
    // The newly earned part stays hidden until the server finishes the transformation.
    private static final EntityDataAccessor<Integer> GROWING_PART = SynchedEntityData.defineId(WildenChimeraServant.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> HOWL_ORIGIN = SynchedEntityData.defineId(WildenChimeraServant.class, EntityDataSerializers.BLOCK_POS);
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private int first, second;
    private static final int ALL_PARTS = WINGS | HORNS | SPIKES;
    private static final float FIRST_UPGRADE = .75F, SECOND_UPGRADE = .50F, FINAL_UPGRADE = .35F;
    private static final int SHIFT_DURATION = 60, REGEN_INTERVAL = 40;
    private int shiftTicks, lowHealthTicks;
    private boolean takingPhaseDamage;
    int howlCooldown, ramCooldown, diveCooldown, spikeCooldown;

    public WildenChimeraServant(EntityType<? extends WildenChimeraServant> type, Level level) {
        super(type, level);
        if (!level.isClientSide) {
            int start = random.nextInt(3);
            first = 1 << start;
            second = 1 << ((start + 1 + random.nextInt(2)) % 3);
        }
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(PARTS, 0);
        entityData.define(ACTION, 0);
        entityData.define(GROWING_PART, 0);
        entityData.define(HOWL_ORIGIN, BlockPos.ZERO);
    }
    public boolean hasPart(int part) { return (entityData.get(PARTS) & ~entityData.get(GROWING_PART) & part) != 0; }
    public int phase() { return 1 + Integer.bitCount(entityData.get(PARTS)); }
    Action action() { return ACTIONS[entityData.get(ACTION)]; }
    void pose(Action pose) {
        if (pose == Action.HOWL) entityData.set(HOWL_ORIGIN, blockPosition());
        entityData.set(ACTION, pose.ordinal());
    }
    public boolean wingsSpread() { return action() == Action.RISE || action() == Action.DIVE || action() == Action.RAM_PREP || action() == Action.RAM; }
    public boolean spikesSpread() { return action() == Action.SPIKE; }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean normal = !source.is(ModDamageSource.DISMISSED) && !source.is(DamageTypes.GENERIC_KILL);
        if (normal && shiftTicks > 0) return false;
        boolean previous = takingPhaseDamage;
        takingPhaseDamage = normal && !level().isClientSide;
        try { return super.hurt(source, amount); }
        finally { takingPhaseDamage = previous; }
    }

    @Override public void setHealth(float health) {
        // Intercept the final health write, after armor, absorption and Forge damage hooks.
        if (takingPhaseDamage && first != 0 && phase() < 4 && health < getHealth()) {
            int next = phase();
            float floor = getMaxHealth() * (next == 1 ? FIRST_UPGRADE : next == 2 ? SECOND_UPGRADE : FINAL_UPGRADE);
            if (getHealth() > floor && health <= floor) {
                health = floor;
                shiftTicks = SHIFT_DURATION;
                entityData.set(GROWING_PART, next == 1 ? first : next == 2 ? second : ALL_PARTS ^ (first | second));
                getNavigation().stop();
            }
        }
        super.setHealth(health);
        // The server alone has the part order; LivingEntity also sets health during construction.
        if (first != 0) updateParts();
    }

    private void updateParts() {
        float hp = getHealth(), max = getMaxHealth();
        if (hp <= 0) return;
        int current = phase() - 1;
        int count = hp >= max ? 0 : Math.max(current,
                hp <= max * FINAL_UPGRADE ? 3 : hp <= max * SECOND_UPGRADE ? 2 : hp <= max * FIRST_UPGRADE ? 1 : 0);
        if (count != current) showParts(count);
    }

    private void showParts(int count) {
        entityData.set(PARTS, count == 0 ? 0 : count == 1 ? first : count == 2 ? first | second : ALL_PARTS);
    }

    @Override public void tick() {
        if (level().isClientSide) {
            tickClientParticles();
        } else {
            updateParts(); // Max-health modifiers can also move a threshold.
            if (shiftTicks > 0 && --shiftTicks == 0) {
                entityData.set(GROWING_PART, 0);
                if (isAlive()) ParticleUtil.spawnPoof((ServerLevel)level(), blockPosition().above());
            }
            float regenCap = getMaxHealth() * FINAL_UPGRADE;
            if (isAlive() && getHealth() < regenCap) {
                if (++lowHealthTicks >= REGEN_INTERVAL) {
                    lowHealthTicks = 0;
                    heal(Math.min(getMaxHealth() * .01F, regenCap - getHealth()));
                }
            } else lowHealthTicks = 0;
            if (howlCooldown > 0) --howlCooldown;
            if (ramCooldown > 0) --ramCooldown;
            if (diveCooldown > 0) --diveCooldown;
            if (spikeCooldown > 0) --spikeCooldown;
        }
        super.tick();
    }

    @OnlyIn(Dist.CLIENT)
    private void tickClientParticles() {
        if (!isAlive()) return;
        if (entityData.get(GROWING_PART) != 0) {
            WildenChimera.spawnPhaseParticles(blockPosition(), level(), phase() - 1);
        } else if (action() == Action.HOWL) {
            ParticleUtil.spawnRitualAreaEffect(entityData.get(HOWL_ORIGIN), level(), random,
                    ParticleColor.defaultParticleColor(), 1 + 2 * (phase() - 1));
        }
    }

    boolean mayPursue() { return shiftTicks == 0 && isAlive() && !isStaying() && !isCommanded() && !isPassenger() && getPacifyTick() <= 0; }

    @Override protected void registerGoals() {
        super.registerGoals();
        targetSelector.addGoal(0, new ChimeraBreakoutTargetGoal(this));
        goalSelector.addGoal(0, new Goal() {
            { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }
            @Override public boolean canUse() { return shiftTicks > 0; }
            @Override public void start() { getNavigation().stop(); }
        });
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(3, new ChimeraServantCombatGoal(this));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.2D, true) {
            @Override public boolean canUse() { return mayPursue() && super.canUse(); }
            @Override public boolean canContinueToUse() { return mayPursue() && super.canContinueToUse(); }
        });
        goalSelector.addGoal(8, new WanderGoal<>(this, 1.0D));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    @Override public boolean canAttack(LivingEntity target) {
        if (target == null || target == this || !super.canAttack(target) || isAlliedTo(target) || MobUtil.areAllies(this, target)) return false;
        UUID owner = getOwnerId();
        if (target instanceof IOwned ally && (getUUID().equals(ally.getOwnerId()) || (owner != null && owner.equals(ally.getOwnerId())))) return false;
        if (target.getPersistentData().hasUUID(WildenHuntData.CHIMERA_PACK)
                && getUUID().equals(target.getPersistentData().getUUID(WildenHuntData.CHIMERA_PACK))) return false;
        if (owner != null && (owner.equals(target.getUUID()) || target instanceof OwnableEntity pet && owner.equals(pet.getOwnerUUID()))) return false;
        return !(target instanceof Player player && (player.isCreative() || player.isSpectator()
                || getMasterOwner() instanceof Player master && !master.canHarmPlayer(player)));
    }

    public boolean mayHit(LivingEntity target) {
        return shiftTicks == 0 && isAlive() && target.isAlive() && getPacifyTick() <= 0 && canAttack(target)
                && (!isGuardingArea() || isWithinGuard(target.blockPosition()))
                && (target == getTarget() || MobUtil.isOwnedTargetable(this, target));
    }

    @Override public boolean doHurtTarget(Entity target) {
        return target instanceof LivingEntity living && mayHit(living) && super.doHurtTarget(target);
    }

    // This ritual boss never accepts Goety's lifetime, including LifeTicks in older saves.
    @Override public void setHasLifespan(boolean ignored) { super.setHasLifespan(false); }
    @Override public void setLifespan(int ignored) { super.setLifespan(0); }
    @Override public boolean hasLifespan() { return false; }

    @Override public void tryKill(Player player) {
        if (level().isClientSide) return;
        if (getKillChance() <= 0) warnKill(player);
        else super.tryKill(player);
    }

    @Override public Predicate<Entity> summonPredicate() {
        return e -> e instanceof WildenChimeraServant && !MainShadows.isAnyShadow(e);
    }

    @Override public int getSummonLimit(LivingEntity owner) {
        // The altar counts loaded servants; a full persistent roster must also reject conversion.
        if (owner != null && level() instanceof ServerLevel level
                && WildenHuntData.get(level).chimeraSlots(owner.getUUID()) == 0) return 0;
        return WildenHuntData.CHIMERA_LIMIT;
    }

    // A shadow still needs a Goety owner for its AI, but never a real servant slot.
    private boolean updateRealSlot(@Nullable UUID owner) {
        return !isAddedToWorld() || !(level() instanceof ServerLevel level) || MainShadows.isAnyShadow(this)
                || WildenHuntData.get(level).bindChimera(getUUID(), owner);
    }

    @Override public void onAddedToWorld() {
        super.onAddedToWorld();
        if (isAlive() && !updateRealSlot(getOwnerId())) removeTrueOwner();
    }
    @Override public void setOwnerId(@Nullable UUID owner) {
        if (isAlive() && !updateRealSlot(owner)) return;
        super.setOwnerId(owner);
    }
    @Override public void setOwnerClientId(int id) {
        if (id >= 0 && level() instanceof ServerLevel level) {
            Entity candidate = level.getEntity(id);
            if (candidate != null && !candidate.getUUID().equals(getOwnerId())) return;
        }
        super.setOwnerClientId(id);
    }
    @Override public void die(DamageSource source) {
        boolean alreadyDead = dead;
        super.die(source);
        // Goety dismiss/tryKill uses lethal damage too. A cancelled death must not issue a seal.
        if (!alreadyDead && dead && isAddedToWorld() && level() instanceof ServerLevel level && !MainShadows.isAnyShadow(this)) {
            updateRealSlot(null);
            ChimeraSoulData.returnSoul(level, this);
        }
    }
    @Override public void remove(RemovalReason reason) {
        if (!dead && reason.shouldDestroy()) updateRealSlot(null);
        super.remove(reason);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        writeSoulTraits(tag);
        tag.putInt("ChimeraParts", phase() - 1);
        tag.putInt("ChimeraShiftTicks", shiftTicks);
        tag.putInt("ChimeraGrowingPart", entityData.get(GROWING_PART));
        tag.putInt("ChimeraRegenTicks", lowHealthTicks);
    }
    public void writeSoulTraits(CompoundTag tag) {
        tag.putInt("ChimeraFirst", first); tag.putInt("ChimeraSecond", second);
        tag.putInt("ChimeraHowlCD", howlCooldown); tag.putInt("ChimeraRamCD", ramCooldown);
        tag.putInt("ChimeraDiveCD", diveCooldown); tag.putInt("ChimeraSpikeCD", spikeCooldown);
    }
    private static boolean validPart(int part) { return part == WINGS || part == HORNS || part == SPIKES; }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (level().isClientSide) return;
        readSoulTraits(tag);
        showParts(Mth.clamp(tag.getInt("ChimeraParts"), 0, 3));
        updateParts(); // Keep earned parts; old two-upgrade saves gain any newly crossed threshold.
        shiftTicks = Mth.clamp(tag.getInt("ChimeraShiftTicks"), 0, SHIFT_DURATION);
        int growing = tag.getInt("ChimeraGrowingPart");
        entityData.set(GROWING_PART, shiftTicks > 0 && validPart(growing) ? growing : 0);
        lowHealthTicks = Mth.clamp(tag.getInt("ChimeraRegenTicks"), 0, REGEN_INTERVAL - 1);
        pose(Action.IDLE);
    }
    public void readSoulTraits(CompoundTag tag) {
        int a = tag.getInt("ChimeraFirst"), b = tag.getInt("ChimeraSecond");
        if (validPart(a) && validPart(b) && a != b) { first = a; second = b; }
        howlCooldown = Math.max(0, tag.getInt("ChimeraHowlCD")); ramCooldown = Math.max(0, tag.getInt("ChimeraRamCD"));
        diveCooldown = Math.max(0, tag.getInt("ChimeraDiveCD")); spikeCooldown = Math.max(0, tag.getInt("ChimeraSpikeCD"));
    }
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 2, state -> {
            Action action = entityData.get(GROWING_PART) != 0 ? Action.HOWL : action();
            RawAnimation clip = action.clip;
            if (action == Action.IDLE && state.isMoving()) clip = isInWater() ? SWIM : RUN;
            else if (hasPart(WINGS) && action == Action.RAM_PREP) clip = WING_PREP;
            else if (hasPart(WINGS) && action == Action.RAM) clip = WING_RAM;
            state.getController().setAnimation(clip);
            return PlayState.CONTINUE;
        }));
    }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}
