package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.void_spells.BlinkSpell;
import com.Polarice3.Goety.utils.BlockFinder;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;

public final class SchoolVoidBlink {
    private SchoolVoidBlink() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveBlink(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.rayTraceResult instanceof EntityHitResult self) || self.getEntity() != owner
                || !GoetySchoolGlyphs.voidBlink(event, owner, MethodSelf.INSTANCE)) return;
        event.setCanceled(true);
        if (!owner.isAlive() || owner.serverLevel() != level) return;

        int range = ModSpells.BLINK.defaultStats().getRange();
        var sight = ModSpells.BLINK.entityResult(level, owner, range, 3);
        Vec3 landing;
        if (sight != null || owner.isShiftKeyDown()) {
            landing = randomLanding(level, owner, sight == null ? null : sight.getEntity(), range);
        } else {
            int reach = 32 + range;
            if (!loadedSightline(level, owner, reach)) return;
            Vec3 aim = Vec3.atBottomCenterOf(BlockPos.containing(BlinkSpell.findTeleportLocation(level, owner, reach)));
            double top = BlockFinder.findGroundY(level, aim.x, aim.y, aim.z);
            landing = groundBelow(level, owner, new Vec3(aim.x, top, aim.z), 8);
        }
        if (landing == null) return;
        var warp = ForgeEventFactory.onEnderTeleport(owner, landing.x, landing.y, landing.z);
        if (warp.isCanceled() || !owner.isAlive() || owner.serverLevel() != level) return;
        Vec3 dest = new Vec3(warp.getTargetX(), warp.getTargetY(), warp.getTargetZ());
        // A listener can redirect, remove support or obstruct the destination. Do not retry past its decision.
        if (!canStand(level, owner, dest)) return;
        moveOnly(level, owner, dest);
        level.playSound(null, owner.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 2, 1);
    }

    @Nullable
    private static Vec3 randomLanding(ServerLevel level, ServerPlayer owner, @Nullable Entity sight, int range) {
        var random = owner.getRandom();
        Vec3 forward = sight == null ? Vec3.ZERO : new Vec3(sight.getX() - owner.getX(),
                sight.getEyeY() - owner.getY(0.5), sight.getZ() - owner.getZ()).normalize().scale(16);
        Vec3 base = owner.position().add(forward);
        int width = sight == null ? 64 + 2 * range : 8;
        int height = sight == null ? width : 16;
        for (int i = 0; i < 64; ++i) {
            Vec3 probe = base.add((random.nextDouble() - 0.5) * width, random.nextInt(height) - height / 2,
                    (random.nextDouble() - 0.5) * width);
            Vec3 landing = groundBelow(level, owner, probe, level.getHeight());
            if (landing != null) return landing;
        }
        return null;
    }

    // Goety's ledge finder uses a normal world ray. Check up to its first obstruction, not chunks beyond that wall.
    private static boolean loadedSightline(ServerLevel level, ServerPlayer owner, int reach) {
        Vec3 start = owner.getEyePosition(1), end = start.add(owner.getViewVector(1).scale(reach));
        var ray = new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, owner);
        return BlockGetter.traverseBlocks(start, end, ray, (ctx, pos) -> {
            if (!level.hasChunksAt(pos.getX() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getZ() + 1)) return Boolean.FALSE;
            var state = level.getBlockState(pos);
            return ctx.getBlockShape(state, level, pos).clip(start, end, pos) != null ? Boolean.TRUE : null;
        }, ctx -> Boolean.TRUE);
    }

    @Nullable
    static Vec3 groundBelow(ServerLevel level, LivingEntity mover, Vec3 probe, int depth) {
        if (!level.isInWorldBounds(BlockPos.containing(probe)) || !loadedFootprint(level, mover, probe)) return null;
        var cell = BlockPos.containing(probe).mutable();
        int bottom = Math.max(level.getMinBuildHeight(), cell.getY() - depth);
        var context = CollisionContext.of(mover);
        // Read the exact top at this x/z. A ray beginning on a ledge can report a point *inside* it.
        double localZ = probe.z - cell.getZ(), localX = probe.x - cell.getX();
        for (; cell.getY() >= bottom; cell.move(Direction.DOWN)) {
            var shape = level.getBlockState(cell).getCollisionShape(level, cell, context);
            if (shape.isEmpty()) continue;
            double top = shape.max(Direction.Axis.Y, localZ, localX);
            if (top == Double.NEGATIVE_INFINITY) continue;
            Vec3 dest = new Vec3(probe.x, cell.getY() + top, probe.z);
            return dest.y <= probe.y + 1.0e-6 && canStand(level, mover, dest) ? dest : null;
        }
        return null;
    }

    private static boolean loadedFootprint(ServerLevel level, LivingEntity mover, Vec3 dest) {
        double r = mover.getBbWidth() * 0.5 + 1; // collision shapes may also inspect their neighbor
        return level.hasChunksAt(Mth.floor(dest.x - r), Mth.floor(dest.z - r), Mth.floor(dest.x + r), Mth.floor(dest.z + r));
    }

    private static boolean canStand(ServerLevel level, LivingEntity mover, Vec3 dest) {
        if (!Double.isFinite(dest.x) || !Double.isFinite(dest.y) || !Double.isFinite(dest.z)) return false;
        AABB box = mover.getBoundingBox().move(dest.subtract(mover.position()));
        var border = level.getWorldBorder();
        if (box.minY <= level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                || box.minX < border.getMinX() || box.maxX > border.getMaxX() || box.minZ < border.getMinZ() || box.maxZ > border.getMaxZ()
                || !loadedFootprint(level, mover, dest) || !level.noCollision(mover, box) || level.containsAnyLiquid(box)) return false;
        AABB soles = new AABB(box.minX, box.minY - 1.0e-5, box.minZ, box.maxX, box.minY, box.maxZ);
        return level.getBlockCollisions(mover, soles).iterator().hasNext();
    }

    static void moveOnly(ServerLevel level, LivingEntity mover, Vec3 dest) {
        mover.stopRiding();
        mover.ejectPassengers();
        mover.teleportTo(dest.x, dest.y, dest.z);
        mover.resetFallDistance();
        if (mover instanceof PathfinderMob mob) mob.getNavigation().stop();
        mover.gameEvent(GameEvent.TELEPORT);
        level.broadcastEntityEvent(mover, (byte) 46);
    }
}
