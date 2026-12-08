package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.api.entities.ally.IServant;
import com.mint.goetyoutlands.goety_outlands;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** Server-only membership, keyed by this incarnation of a fighter, not by its owner or roster entry. */
@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class ShadowLineage {
    private static final String ROOT = "goety_outlands:shadow_root", PARENT = "goety_outlands:shadow_parent";
    private static final String CASTER = "goety_outlands:shadow_caster", CREDIT = "goety_outlands:shadow_credit";
    // Bound by active slots + actually loaded descendants. No retained worlds, unloaded UUID lists or entities.
    private static final Map<UUID, Family> LIVE = new HashMap<>();
    @Nullable private static Entity emitter;

    private static final class Family {
        final UUID root;
        final ResourceKey<Level> dimension;
        final Set<UUID> children = new HashSet<>();
        boolean closing;
        Family(UUID root, ServerLevel level) { this.root = root; this.dimension = level.dimension(); }
    }

    private ShadowLineage() {}

    public static void tick(Entity who, boolean passenger) {
        Entity previous = emitter;
        emitter = who;
        try { if (passenger) who.rideTick(); else who.tick(); }
        finally { emitter = previous; }
    }

    static void discard(Entity who) {
        // Native death-splits can add entities synchronously even during discard().
        Entity previous = emitter;
        emitter = who;
        try { who.discard(); } finally { emitter = previous; }
    }

    static void open(ServerLevel level, UUID root) { LIVE.put(root, new Family(root, level)); }

    static boolean child(Entity e) { return e instanceof IServant && e.getPersistentData().hasUUID(ROOT); }

    @Nullable
    private static LivingEntity caster(Entity actor) {
        if (actor instanceof LivingEntity living) return living;
        if (actor instanceof TraceableEntity shot && shot.getOwner() instanceof LivingEntity shooter) return shooter;
        return actor instanceof IOwned owned ? owned.getTrueOwner() : null;
    }

    @Nullable
    private static UUID parent(LivingEntity born, IServant servant) {
        UUID owner = servant.getOwnerId();
        if (owner == null) return null;
        if (emitter != null && emitter != born && emitter.level() == born.level()) {
            LivingEntity source = caster(emitter);
            // Some native goals credit their own owner instead of themselves. Prefer the actual caller
            // in precisely that case; an unrelated servant of the same player is not evidence of lineage.
            if (source instanceof IOwned owned && MainShadows.isAnyShadow(source)
                    && (owner.equals(source.getUUID()) || owner.equals(owned.getOwnerId()))) return source.getUUID();
            if (!(emitter instanceof LivingEntity) && (emitter instanceof TraceableEntity || emitter instanceof IOwned)) {
                var tag = emitter.getPersistentData();
                if (tag.hasUUID(CASTER) && (owner.equals(tag.getUUID(CASTER))
                        || tag.hasUUID(CREDIT) && owner.equals(tag.getUUID(CREDIT)))) return tag.getUUID(CASTER);
            }
        }
        return LIVE.containsKey(owner) || MainShadows.isMainId(owner) ? owner : null;
    }

    private static boolean active(@Nullable Family f, Level level) {
        return f != null && !f.closing && f.dimension == level.dimension();
    }

    private static void mark(LivingEntity child, Family family, UUID parent) {
        child.getPersistentData().putUUID(ROOT, family.root);
        child.getPersistentData().putUUID(PARENT, parent);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void identify(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof LivingEntity born)
                || !(born instanceof IServant servant) || MainShadows.isProjection(born)) return;
        if (child(born)) {
            // A real chunk reload may resume its still-active family; copied/captured NBT cannot create a new fighter.
            Family f = LIVE.get(born.getPersistentData().getUUID(ROOT));
            if (!event.loadedFromDisk() || !active(f, level) || LIVE.containsKey(born.getUUID())) event.setCanceled(true);
        } else if (!event.loadedFromDisk()) {
            UUID id = parent(born, servant);
            if (id == null) return;
            Family f = LIVE.get(id);
            if (active(f, level) && !LIVE.containsKey(born.getUUID())) mark(born, f, id);
            else event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity e = event.getEntity();
        if (e instanceof LivingEntity living) {
            if (child(living)) enroll(level, living, !event.loadedFromDisk());
        } else if (!event.loadedFromDisk() && (e instanceof TraceableEntity || e instanceof IOwned)) {
            LivingEntity source = caster(e);
            if (source instanceof IOwned owned && MainShadows.isAnyShadow(source)) {
                e.getPersistentData().putUUID(CASTER, source.getUUID());
                UUID credit = owned.getOwnerId();
                if (credit != null) e.getPersistentData().putUUID(CREDIT, credit);
            }
        }
    }

    // Conversion spells may assign the caster only *after* Mob.convertTo has already added the result.
    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void converted(LivingConversionEvent.Post event) {
        LivingEntity born = event.getOutcome();
        if (!(born.level() instanceof ServerLevel level) || !(born instanceof IServant servant)
                || !born.isAddedToWorld() || MainShadows.isAnyShadow(born)) return;
        UUID id = parent(born, servant);
        if (id == null) return;
        Family f = LIVE.get(id);
        if (!active(f, level)) { discard(born); return; }
        mark(born, f, id);
        enroll(level, born, true);
    }

    private static void enroll(ServerLevel level, LivingEntity child, boolean newborn) {
        Family f = LIVE.get(child.getPersistentData().getUUID(ROOT));
        if (active(f, level) && f.children.add(child.getUUID())) {
            LIVE.put(child.getUUID(), f);
            ShadowStrength.prepareChild(child, newborn);
        }
    }

    static void close(ServerLevel level, UUID root) {
        Family f = LIVE.get(root);
        if (f == null || !root.equals(f.root) || f.closing) return;
        f.closing = true;
        for (UUID id : f.children) {
            Entity member = level.getEntity(id); // Loaded UUID index only; never force-load a dormant branch.
            if (member != null && !member.isRemoved()) discard(member);
            LIVE.remove(id);
        }
        f.children.clear();
        LIVE.remove(root);
    }

    @SubscribeEvent
    public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof IServant)) return;
        UUID id = event.getEntity().getUUID();
        Family f = LIVE.get(id);
        if (f == null || f.closing) return;
        if (f.root.equals(id)) close(level, id);
        else { f.children.remove(id); LIVE.remove(id); }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { LIVE.clear(); emitter = null; }
}
