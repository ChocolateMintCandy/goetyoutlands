package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.api.entities.ally.IServant;
import com.Polarice3.Goety.common.entities.neutral.SummonedFlying;
import com.Polarice3.Goety.utils.MobUtil;
import com.mint.goetyoutlands.common.data.ShadowRosterData;
import com.mint.goetyoutlands.goety_outlands;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class MainShadows {
    // Application-defined UUIDv8 domain. The native spawn packet identifies a *specific instance*
    // from its very first frame, even when tracking begins long after the emergence has ended.
    private static final long DOMAIN = 0x4754534800008000L, MASK = 0xffffffff0000f000L;
    private static final String LINK = "goety_outlands:main_shadow";
    private static final EquipmentSlot[] EQUIPMENT = EquipmentSlot.values();
    // Server thread only; a fighting servant can outlast its wearer's combat window. No world/entity refs.
    private static final Map<UUID, Group> GROUPS = new HashMap<>();
    private static LivingEntity admitting;

    private static final class Group {
        final ResourceKey<Level> dimension;
        final Slot[] slots = new Slot[ShadowRosterData.MAX_SELECTED];
        long nextFill;
        final ShadowUpkeep upkeep = new ShadowUpkeep();
        NearbyTops tops;
        Group(ResourceKey<Level> dimension) { this.dimension = dimension; }
        int find(UUID source) {
            for (int i = 0; i < slots.length; i++) if (slots[i] != null && slots[i].source.equals(source)) return i;
            return -1;
        }
        int free() { for (int i = 0; i < slots.length; i++) if (slots[i] == null) return i; return -1; }
    }

    private static final class Slot {
        final UUID source, gate, actor;
        final long start;
        final AABB room;
        final Site site;
        final ShadowSnapshot initialOutfit;
        boolean released, hadTarget;
        long idleUntil;
        Slot(UUID source, ShadowEmergence gate, LivingEntity actor, Site site, ShadowSnapshot initialOutfit) {
            this.source = source; this.gate = gate.getUUID(); this.actor = actor.getUUID();
            this.start = gate.level().getGameTime(); this.room = actor.getBoundingBox(); this.site = site;
            this.initialOutfit = initialOutfit;
        }
    }

    private MainShadows() {}
    public static boolean isProjection(Entity entity) {
        return entity instanceof IServant && isMainId(entity.getUUID());
    }
    static boolean isMainId(UUID id) { return (id.getMostSignificantBits() & MASK) == DOMAIN; }
    public static boolean isAnyShadow(Entity entity) { return isProjection(entity) || ShadowLineage.child(entity); }
    private static boolean ownedBy(IServant s, ServerPlayer p) {
        return p.getUUID().equals(s.getOwnerId()) || s.getMasterOwner() == p;
    }

    static void tick(ServerPlayer owner) {
        UUID playerId = owner.getUUID();
        Group group = GROUPS.get(playerId);
        boolean wearerFighting = ShadowCombatState.isInCombat(owner);
        if (!wearerFighting && group == null) return;
        if (!wearerFighting && !ShadowBinding.available(owner)) {
            clear(owner, owner.isAlive() && !owner.isSpectator() ? Exit.WITHDRAW : Exit.SILENT);
            return;
        }
        ServerLevel level = owner.serverLevel();
        ShadowRosterData data = ShadowRosterData.get(level);
        if (group == null) {
            if (data.selectedAt(playerId, 0) == null) return;
            group = new Group(level.dimension());
            GROUPS.put(playerId, group);
        }
        long now = level.getGameTime();
        int occupied = maintain(owner, data, group, now, wearerFighting);
        // Personal aggro can keep an existing actor, never open or refill a summoning slot.
        if (!wearerFighting) {
            if (occupied == 0) GROUPS.remove(playerId);
            return;
        }
        if (now < group.nextFill || occupied == group.slots.length) return;
        group.nextFill = now + 10;
        int budget = ShadowUpkeep.capacity(owner);
        for (int i = 0; occupied < budget && i < ShadowRosterData.MAX_SELECTED; i++) {
            ShadowRosterData.Entry row = data.selectedAt(playerId, i);
            if (row == null) break;
            if (group.find(row.id()) >= 0 || ShadowCombatState.isOnDefeatCooldown(owner, row.id())) continue;
            int free = group.free();
            if (free < 0) break;
            group.slots[free] = begin(owner, data, row, group, i);
            if (group.slots[free] != null) occupied++;
        }
    }

    private static int maintain(ServerPlayer owner, ShadowRosterData data, Group group, long now, boolean fighting) {
        UUID id = owner.getUUID();
        ServerLevel level = owner.serverLevel();
        int occupied = 0, active = 0;
        for (int i = 0; i < group.slots.length; i++) {
            Slot s = group.slots[i];
            if (s == null) continue;
            if (!data.isSelected(id, s.source) || (s.released && !advance(owner, s, now, fighting))) {
                retire(level, group, i, Exit.WITHDRAW, null);
            } else {
                occupied++;
                if (s.released) active++;
            }
        }
        int keep = group.upkeep.settle(owner, now, active);
        if (keep == active && occupied == active) return occupied;
        int ranked = 0, live = keep, budget = -1;
        for (int order = 0; order < ShadowRosterData.MAX_SELECTED; order++) {
            var row = data.selectedAt(id, order);
            if (row == null) break;
            int i = group.find(row.id());
            if (i < 0) continue;
            Slot s = group.slots[i];
            if (s.released) {
                if (ranked++ < keep) continue;
            } else {
                boolean ready = now - s.start >= ShadowEmergence.SURFACE;
                if (ready && budget < 0) budget = ShadowUpkeep.capacity(owner);
                if ((!ready || live < budget) && advance(owner, s, now, fighting)) {
                    if (s.released) {
                        live++;
                        group.upkeep.admitted(now);
                    }
                    continue;
                }
            }
            retire(level, group, i, Exit.WITHDRAW, null);
            occupied--;
        }
        return occupied;
    }

    private static Slot begin(ServerPlayer owner, ShadowRosterData data, ShadowRosterData.Entry row, Group group, int index) {
        ServerLevel level = owner.serverLevel();
        ShadowSnapshot snapshot = data.snapshot(owner.getUUID(), row.id());
        for (ServerLevel dimension : level.getServer().getAllLevels()) {
            Entity original = dimension.getEntity(row.id()); // loaded UUID index only; never request a chunk ticket
            if (original == null) continue;
            if (!(original instanceof LivingEntity living) || !(living instanceof IServant s) || !living.isAlive()
                    || isAnyShadow(living) || !ownedBy(s, owner)) return null;
            snapshot = data.refresh(owner.getUUID(), living);
            break;
        }
        if (snapshot == null || snapshot.sourceHealth() <= 0) return null; // An old outfit needs one sighting of its original.
        LivingEntity actor = snapshot.create(level, row.type(), owner.getX(), owner.getY(), owner.getZ(), owner.getYRot());
        if (actor == null) return null;
        UUID random = actor.getUUID();
        actor.setUUID(new UUID((random.getMostSignificantBits() & ~MASK) | DOMAIN, random.getLeastSignificantBits()));
        Site site = place(level, owner, actor, group, index);
        if (site == null) return null;
        IServant servant = (IServant) actor;
        servant.setTrueOwner(owner);
        servant.setHostile(false);
        if (actor instanceof Mob mob) {
            ShadowLineage.restrictItems(mob);
            for (EquipmentSlot slot : EQUIPMENT) mob.setDropChance(slot, 0);
        }
        CompoundTag link = new CompoundTag();
        link.putUUID("Owner", owner.getUUID()); link.putUUID("Original", row.id());
        actor.getPersistentData().put(LINK, link);
        ShadowEmergence gate = ShadowEmergence.begin(actor, row.type(), snapshot);
        return level.addFreshEntity(gate) ? new Slot(row.id(), gate, actor, site, snapshot) : null;
    }

    private enum Site { GROUND, AIR }

    // Sample loaded columns once per airborne fill, not once per servant. Only coordinates are cached.
    private static final class NearbyTops {
        static final int RADIUS = 5, MAX_DROP = 6;
        final Vec3[] points = new Vec3[(2 * RADIUS + 1) * (2 * RADIUS + 1)];
        int count;
        long sampledAt = Long.MIN_VALUE;

        void sample(ServerLevel level, ServerPlayer owner) {
            long now = level.getGameTime();
            if (sampledAt == now) return;
            sampledAt = now;
            count = 0;
            double px = owner.getX(), y = owner.getY(), pz = owner.getZ();
            for (int dx = -RADIUS; dx <= RADIUS; dx++) for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
                double x = dx == 0 ? px : Mth.floor(px) + dx + .5, z = dz == 0 ? pz : Mth.floor(pz) + dz + .5;
                if (!level.hasChunkAt(BlockPos.containing(x, y, z))) continue;
                Vec3 from = new Vec3(x, y + .001, z), to = new Vec3(x, y - MAX_DROP - .001, z);
                BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
                Vec3 top = hit.getLocation();
                if (hit.getType() == HitResult.Type.BLOCK && !hit.isInside() && hit.getDirection() == Direction.UP
                        && top.y <= y + 1e-7 && y - top.y <= MAX_DROP + 1e-7) points[count++] = top;
            }
        }

        boolean nearestFit(ServerLevel level, ServerPlayer owner, LivingEntity actor, Group group) {
            Vec3 best = null;
            double nearest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < count; i++) {
                Vec3 p = points[i];
                double distance = owner.distanceToSqr(p);
                if (distance >= nearest || actor.getType().isBlockDangerous(level.getBlockState(BlockPos.containing(p.x, p.y - .001, p.z)))) continue;
                actor.moveTo(p.x, p.y, p.z, owner.getYRot(), 0);
                AABB room = actor.getBoundingBox();
                if (availableRoom(level, actor, room) && !overlapsGate(group, room) && visibleSite(level, owner, room)) {
                    best = p; nearest = distance;
                }
            }
            if (best == null) return false;
            actor.moveTo(best.x, best.y, best.z, owner.getYRot(), 0);
            return true;
        }
    }

    private static boolean flies(LivingEntity actor) {
        // Check the fresh fighter's native locomotion, never the original's temporary NoGravity flag.
        return actor instanceof SummonedFlying || actor instanceof FlyingMob || actor instanceof FlyingAnimal
                || actor instanceof Mob mob && (mob.getNavigation() instanceof FlyingPathNavigation
                || mob.getMoveControl() instanceof FlyingMoveControl);
    }

    private static boolean visibleSite(ServerLevel level, ServerPlayer owner, AABB room) {
        Vec3 eye = owner.getEyePosition(), to = room.getCenter();
        return level.hasChunksAt(Mth.floor(Math.min(eye.x, to.x)), Mth.floor(Math.min(eye.z, to.z)),
                Mth.floor(Math.max(eye.x, to.x)), Mth.floor(Math.max(eye.z, to.z)))
                && level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
    }

    private static Site place(ServerLevel level, ServerPlayer owner, LivingEntity actor, Group group, int index) {
        boolean inAir = !owner.onGround() && !owner.isInWaterOrBubble() && !owner.isInLava();
        if (inAir) {
            if (group.tops == null) group.tops = new NearbyTops();
            group.tops.sample(level, owner);
            if (group.tops.count > 0) return group.tops.nearestFit(level, owner, actor, group) ? Site.GROUND : null;
            if (!flies(actor)) return null;
        }
        double radius = Math.max(2.65, actor.getBbWidth() + 1.5);
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = owner.getYRot() * Mth.DEG_TO_RAD + index * (2 * Math.PI / 5) + attempt * 2.399963;
            double r = radius + (attempt >= 6 ? 2 : 0);
            double x = owner.getX() - Math.sin(angle) * r, z = owner.getZ() + Math.cos(angle) * r;
            if (!level.hasChunkAt(BlockPos.containing(x, owner.getY(), z))) continue;
            double y = owner.getY();
            if (!inAir) {
                Vec3 above = new Vec3(x, y + 1.5, z);
                BlockHitResult floor = level.clip(new ClipContext(above, above.add(0, -4.5, 0), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, actor));
                if (floor.getType() == HitResult.Type.MISS || floor.getDirection() != Direction.UP || floor.isInside()) continue;
                y = floor.getLocation().y;
            }
            actor.moveTo(x, y, z, owner.getYRot(), 0);
            AABB bb = actor.getBoundingBox();
            if (availableRoom(level, actor, bb) && !overlapsGate(group, bb) && (!inAir || visibleSite(level, owner, bb)))
                return inAir ? Site.AIR : Site.GROUND;
        }
        return null;
    }
    private static boolean overlapsGate(Group group, AABB room) {
        for (Slot s : group.slots) if (s != null && !s.released && s.room.intersects(room)) return true;
        return false;
    }
    private static boolean availableRoom(ServerLevel level, LivingEntity actor, AABB bb) {
        return bb.minY >= level.getMinBuildHeight() && bb.maxY <= level.getMaxBuildHeight()
                && level.hasChunksAt(Mth.floor(bb.minX), Mth.floor(bb.minZ), Mth.floor(bb.maxX), Mth.floor(bb.maxZ))
                && level.getWorldBorder().isWithinBounds(bb) && level.noCollision(actor, bb.deflate(0.001))
                && !level.containsAnyLiquid(bb) && level.getEntitiesOfClass(LivingEntity.class, bb, LivingEntity::isAlive).isEmpty();
    }

    private static boolean hasEnemy(ServerPlayer owner, LivingEntity actor) {
        if (!(actor instanceof Mob mob)) return false;
        LivingEntity target = mob.getTarget();
        return target != null && target != owner && target != actor && target.isAlive() && target.level() == actor.level()
                && mob.canAttack(target) && !MobUtil.areAllies(owner, target) && !MobUtil.areAllies(mob, target)
                && (!(target instanceof Player player) || owner.canHarmPlayer(player));
    }

    private static boolean advance(ServerPlayer owner, Slot s, long now, boolean wearerFighting) {
        ServerLevel level = owner.serverLevel();
        if (s.released) {
            if (!(level.getEntity(s.actor) instanceof LivingEntity actor) || !actor.isAlive()) return false;
            if (hasEnemy(owner, actor)) {
                s.hadTarget = true;
                return true;
            }
            if (s.hadTarget) {
                s.hadTarget = false;
                s.idleUntil = now + ShadowCombatState.DISENGAGE_TICKS;
            }
            return wearerFighting || now < s.idleUntil;
        }
        if (!wearerFighting || !(level.getEntity(s.gate) instanceof ShadowEmergence gate)) return false;
        if (now - s.start < ShadowEmergence.SURFACE) return true;
        LivingEntity actor = gate.release();
        if (actor == null || !availableRoom(level, actor, s.room)) return false;
        if (s.site == Site.GROUND && !level.getBlockCollisions(actor, s.room.move(0, -.035, 0)).iterator().hasNext()) return false;
        if (!ShadowStrength.prepareMain(actor, s.initialOutfit.sourceHealth())) return false;
        // A loaded or captured duplicate must never regain the right to enter the world.
        admitting = actor;
        ShadowLineage.open(level, s.actor);
        try { return s.released = level.addFreshEntity(actor); }
        finally {
            admitting = null;
            if (!s.released) ShadowLineage.close(level, s.actor);
        }
    }
    private enum Exit { WITHDRAW, SILENT }

    private static void retire(ServerLevel level, Group group, int i, Exit mode, @Nullable LivingEntity defeated) {
        Slot s = group.slots[i];
        group.slots[i] = null; // A death and a subsequent KILLED notification must only retire this instance once.
        if (s == null || level == null) return;
        Entity gate = level.getEntity(s.gate), actor = defeated != null ? defeated : level.getEntity(s.actor);
        ShadowEmergence visual = null;
        if (mode == Exit.WITHDRAW) {
            if (actor instanceof LivingEntity body && (defeated != null || body.isAlive()) && level.hasChunkAt(body.blockPosition()))
                visual = ShadowEmergence.withdraw(body, s.initialOutfit);
            else if (!s.released && gate instanceof ShadowEmergence entrance) visual = entrance.foldEntrance();
        }
        ShadowLineage.close(level, s.actor);
        if (gate != null) gate.discard();
        if (actor != null && !actor.isRemoved()) ShadowLineage.discard(actor); // administrative removal is not a defeat
        if (visual != null) level.addFreshEntity(visual); // Pure presentation: never put it back in the slot.
    }
    static void clear(ServerPlayer owner) { clear(owner, Exit.SILENT); }

    private static void clear(ServerPlayer owner, Exit mode) {
        Group group = GROUPS.remove(owner.getUUID());
        if (group == null) return;
        ServerLevel level = owner.serverLevel().getServer().getLevel(group.dimension);
        for (int i = 0; i < group.slots.length; i++) retire(level, group, i, mode, null);
    }

    private static void died(ServerLevel level, LivingEntity dead) {
        if (!(dead instanceof IServant) || ShadowLineage.child(dead)) return;
        MinecraftServer server = level.getServer();
        if (isProjection(dead)) {
            CompoundTag link = dead.getPersistentData().getCompound(LINK);
            if (!link.hasUUID("Owner") || !link.hasUUID("Original")) return;
            UUID owner = link.getUUID("Owner"), original = link.getUUID("Original");
            Group group = GROUPS.get(owner);
            int i = group == null ? -1 : group.find(original);
            if (i < 0 || !group.slots[i].actor.equals(dead.getUUID())) return;
            ServerPlayer player = server.getPlayerList().getPlayer(owner);
            if (player != null) ShadowCombatState.recordMainShadowDefeat(player, original);
            retire(level, group, i, Exit.WITHDRAW, dead);
        } else {
            forgetOriginal(level, dead.getUUID());
        }
    }

    /** For confirmed death or sacrifice only. An unloaded original still owns its roster entry. */
    public static void forgetOriginal(ServerLevel level, UUID original) {
        for (UUID owner : ShadowRosterData.get(level).removeDeadOriginal(original)) {
            Group group = GROUPS.get(owner);
            int i = group == null ? -1 : group.find(original);
            if (i >= 0) retire(level.getServer().getLevel(group.dimension), group, i, Exit.SILENT, null);
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void death(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (event.isCanceled() || !(dead.level() instanceof ServerLevel level)) return;
        if (dead instanceof ServerPlayer owner) {
            // Remove projections before Goety chooses a servant to hold the player's death drops.
            clear(owner);
            ShadowCombatState.leaveCombat(owner);
        } else {
            died(level, dead);
        }
    }
    @SubscribeEvent public static void removed(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof LivingEntity living
                && living.getRemovalReason() == Entity.RemovalReason.KILLED) died(level, living);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) clear(owner);
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) { GROUPS.clear(); admitting = null; }
    @SubscribeEvent public static void track(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer owner) || !(event.getTarget() instanceof LivingEntity living)
                || !(living instanceof IServant servant) || isAnyShadow(living)) return;
        ShadowRosterData data = ShadowRosterData.get(owner.serverLevel());
        if (!data.contains(owner.getUUID(), living.getUUID()) || !living.isAlive() || !ownedBy(servant, owner)) return;
        ShadowSnapshot saved = data.snapshot(owner.getUUID(), living.getUUID());
        if (saved == null || saved.sourceHealth() <= 0) data.refresh(owner.getUUID(), living);
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void join(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && e.getEntity() instanceof IServant && e.getEntity() != admitting
                && (isProjection(e.getEntity()) || e.getEntity().getPersistentData().contains(LINK))) e.setCanceled(true);
    }
    @SubscribeEvent public static void travel(EntityTravelToDimensionEvent e) { if (isAnyShadow(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void convert(LivingConversionEvent.Pre e) { if (isAnyShadow(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void drops(LivingDropsEvent e) { if (isAnyShadow(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void xp(LivingExperienceDropEvent e) { if (isAnyShadow(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void interact(PlayerInteractEvent.EntityInteract e) {
        if (isAnyShadow(e.getTarget())) { e.setCancellationResult(InteractionResult.FAIL); e.setCanceled(true); }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void interactAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if (isAnyShadow(e.getTarget())) { e.setCancellationResult(InteractionResult.FAIL); e.setCanceled(true); }
    }
}
