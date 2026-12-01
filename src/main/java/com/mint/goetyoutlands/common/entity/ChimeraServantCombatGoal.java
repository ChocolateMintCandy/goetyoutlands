package com.mint.goetyoutlands.common.entity;

import com.hollingsworth.arsnouveau.common.entity.EntityChimeraProjectile;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.common.data.WildenHuntData;
import com.mint.goetyoutlands.event.ChimeraDiveExplosion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.EnumSet;

import static com.mint.goetyoutlands.common.entity.WildenChimeraServant.*;

/** A single committed action owns movement. No hostile boss target selector, block destruction or indiscriminate explosion. */
final class ChimeraServantCombatGoal extends Goal {
    private final WildenChimeraServant mob;
    private Action pending = Action.IDLE;
    private int targetId, elapsed, duration;
    private double hoverY;
    private Vec3 divePoint;

    ChimeraServantCombatGoal(WildenChimeraServant mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private boolean valid(LivingEntity target) {
        return target != null && mob.mayPursue() && mob.mayHit(target) && mob.hasLineOfSight(target)
                && mob.distanceToSqr(target) <= 32 * 32;
    }

    @Override public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (!mob.onGround() || mob.isInWaterOrBubble() || !valid(target)) return false;
        if (mob.howlCooldown == 0 && canCallPack()) pending = Action.HOWL;
        else if (mob.hasPart(WINGS) && mob.diveCooldown == 0 && mob.distanceToSqr(target) >= 16
                && mob.level().noCollision(mob, mob.getBoundingBox().expandTowards(0, 5, 0))) pending = Action.RISE;
        else if (mob.hasPart(HORNS) && mob.ramCooldown == 0 && target.onGround() && mob.distanceToSqr(target) <= 20 * 20) pending = Action.RAM_PREP;
        else if (mob.hasPart(SPIKES) && mob.spikeCooldown == 0) pending = Action.SPIKE;
        else return false;
        targetId = target.getId();
        return true;
    }

    private boolean canCallPack() {
        WildenHuntData data = WildenHuntData.get((ServerLevel)mob.level());
        return data.chimeraWolfSlots(mob.getUUID()) > 0 || (mob.phase() > 1 && data.reinforcementSlots(mob.getUUID()) > 0);
    }

    @Override public boolean canContinueToUse() {
        LivingEntity target = mob.getTarget();
        if (elapsed >= duration || target == null || target.getId() != targetId || !valid(target)) return false;
        return switch (mob.action()) {
            case RISE, DIVE -> mob.hasPart(WINGS);
            case RAM_PREP, RAM -> mob.hasPart(HORNS);
            case SPIKE -> mob.hasPart(SPIKES);
            case HOWL -> true;
            default -> false;
        };
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        elapsed = 0;
        mob.getNavigation().stop();
        mob.pose(pending);
        // Commit cooldown before any windup or spawn, so cancellation and chunk reload cannot replay it.
        int strength = Math.min(3, mob.phase()); // A third part must not extend the existing summon wave or shorten other cooldowns.
        int modifier = 300 / (strength + 1);
        switch (pending) {
            case HOWL -> {
                duration = 40 + 20 * strength;
                mob.howlCooldown = 300 + mob.getRandom().nextInt(101); // 15–20 seconds in every phase.
                mob.playSound(SoundEvents.WOLF_HOWL, 1.0F, .2F);
            }
            case RAM_PREP -> { duration = 65; mob.ramCooldown = 300 + mob.getRandom().nextInt(201 + modifier); }
            case RISE -> { duration = 90; hoverY = mob.getY() + 8; mob.diveCooldown = 200 + mob.getRandom().nextInt(201) + modifier; }
            case SPIKE -> { duration = 120; mob.spikeCooldown = 400 + mob.getRandom().nextInt(201) + modifier; }
            default -> duration = 0;
        }
    }

    @Override public void tick() {
        if (!canContinueToUse()) { stop(); return; }
        ++elapsed;
        LivingEntity target = mob.getTarget();
        mob.getLookControl().setLookAt(target, 30, 30);
        switch (mob.action()) {
            case HOWL -> { if (elapsed % 20 == 0) summonWave((ServerLevel)mob.level(), target); }
            case RAM_PREP -> {
                if (elapsed >= (mob.hasPart(WINGS) ? 20 : 25)) {
                    mob.pose(Action.RAM);
                    if (mob.hasPart(WINGS)) {
                        Vec3 leap = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
                        mob.setDeltaMovement(leap.scale(1.15).add(0, .6, 0));
                        mob.hasImpulse = true;
                    }
                    mob.getNavigation().moveTo(target, 1.5D);
                }
            }
            case RAM -> {
                if (mob.getBoundingBox().inflate(1).intersects(target.getBoundingBox())) {
                    if (mob.doHurtTarget(target)) target.knockback(3, mob.getX() - target.getX(), mob.getZ() - target.getZ());
                    stop();
                } else if (mob.horizontalCollision || (elapsed % 5 == 0 && !mob.getNavigation().moveTo(target, 1.5D))) stop();
            }
            case RISE -> {
                if (mob.verticalCollision && !mob.onGround() && mob.getY() + 1 < hoverY) { stop(); return; }
                mob.resetFallDistance();
                mob.setDeltaMovement(0, Math.max(-.1, Math.min(.55, hoverY - mob.getY())), 0);
                if (elapsed >= 60) {
                    divePoint = target.position();
                    mob.pose(Action.DIVE);
                }
            }
            case DIVE -> {
                mob.resetFallDistance();
                Vec3 delta = divePoint.subtract(mob.position());
                if (delta.lengthSqr() <= 2.25 || mob.onGround() || mob.horizontalCollision || mob.verticalCollision) {
                    ChimeraDiveExplosion.detonate((ServerLevel)mob.level(), mob, mob::mayHit);
                    if (mob.hasPart(SPIKES)) releaseSpikes(null);
                    stop();
                } else mob.setDeltaMovement(delta.normalize().scale(Math.min(1.5, delta.length())));
            }
            case SPIKE -> {
                if (elapsed % 20 == 0) releaseSpikes(target);
            }
            default -> { }
        }
    }

    private void summonWave(ServerLevel level, LivingEntity target) {
        WildenHuntData data = WildenHuntData.get(level);
        int phase = Math.min(3, mob.phase());
        WildenHunterServant.summonWolf(level, mob, data, mob.getUUID(), 600 + phase * 60);
        if (data.reinforcementSlots(mob.getUUID()) == 0) return;
        // Ars tests wing, horn, then spike; at most one reinforcement in addition to this wave's wolf.
        int bound = 8 - phase;
        MagicSchoolServant aide;
        if (mob.hasPart(WINGS) && mob.getRandom().nextInt(bound) == 0) aide = ModEntities.WILDEN_STALKER_SERVANT.get().create(level);
        else if (mob.hasPart(HORNS) && mob.getRandom().nextInt(bound) == 0) aide = ModEntities.WILDEN_HUNTER_SERVANT.get().create(level);
        else if (mob.hasPart(SPIKES) && mob.getRandom().nextInt(bound) == 0) aide = ModEntities.WILDEN_GUARDIAN_SERVANT.get().create(level);
        else return;
        if (aide == null || !WildenHunterServant.placeSummon(level, mob, aide)) return;
        aide.setTrueOwner(mob);
        aide.getPersistentData().putUUID(WildenHuntData.CHIMERA_PACK, mob.getUUID());
        aide.setPersistenceRequired();
        ForgeEventFactory.onFinalizeSpawn(aide, level, level.getCurrentDifficultyAt(aide.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        aide.setTarget(target);
        level.addFreshEntity(aide);
    }

    private void releaseSpikes(@javax.annotation.Nullable LivingEntity target) {
        // On impact, distribute an untargeted ring; ordinary spike volleys retain their aimed shot.
        float offset = target == null ? mob.getRandom().nextFloat() * 360 : 0;
        for (int i = 0; i < 12; i++) {
            EntityChimeraProjectile spike = ModEntities.WILDEN_CHIMERA_SPIKE.get().create(mob.level());
            if (spike == null) return;
            spike.setOwner(mob);
            spike.setPos(mob.getX(), mob.getY() + 1.4, mob.getZ());
            if (target == null) {
                spike.shootFromRotation(mob, -12 - mob.getRandom().nextInt(18), offset + 30 * i, 0, 1.2F, 1);
            } else if (i == 0) {
                double dx = target.getX() - mob.getX(), dz = target.getZ() - mob.getZ();
                spike.shoot(dx, target.getY(.33) - spike.getY() + Math.sqrt(dx * dx + dz * dz) * .2, dz, 1.6F, 1);
            } else spike.shootFromRotation(mob, -mob.getRandom().nextInt(35), mob.getRandom().nextInt(360), 0, 1.2F, 1);
            mob.level().addFreshEntity(spike);
        }
    }

    @Override public void stop() {
        if (mob.action() == Action.RISE || mob.action() == Action.DIVE) { mob.resetFallDistance(); mob.setDeltaMovement(Vec3.ZERO); }
        mob.pose(Action.IDLE);
        mob.getNavigation().stop();
        divePoint = null;
        pending = Action.IDLE;
        duration = 0;
    }
}
