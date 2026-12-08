package com.mint.goetyoutlands.common.shadow;

import com.mint.goetyoutlands.Register.TenShadowsMotionSync;
import com.mint.goetyoutlands.Register.TenShadowsWheelSync;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** Player-owned phenomenon knowledge. This is separate from the expiring, HP-loss-based damage layers. */
@ApiStatus.Internal
public final class TenShadowsCountermeasures {
    private static final int CAPACITY = 5;
    private static final String KEY = "goety_outlands:countermeasures", ORDER = "Mastered", STUDY = "Learning", UNITS = "Units";
    private static final String LAST_BODY = "goety_outlands:last_studied_arrow_target";
    private static final UUID RESISTANCE = UUID.fromString("18ed8628-19cd-46eb-babe-67220d969501");

    private static final int EXPOSURE = 5 * SharedConstants.TICKS_PER_SECOND;
    enum Kind {
        PUSH("knockback", 5), ARROW("arrow", 5), FIRE("burning"), FREEZE("freezing"), DROWN("drowning", 5),
        POISON("poison"), WITHER("wither"), LEVITATE("levitation"), TERRAIN("terrain_drag"),
        SLOW("slowness"), WEAK("weakness"), FATIGUE("mining_fatigue"), BLIND("blindness"), DARK("darkness"),
        STUN("goety:stunned"), TANGLE("goety:tangled");
        final String id;
        final int goal, bit;
        Kind(String id) { this(id, EXPOSURE); }
        Kind(String id, int goal) { this.id = id; this.goal = goal; this.bit = 1 << ordinal(); }
    }
    // Ordinals are only frame-local bits, never persisted. Old and future string IDs keep their FIFO seats.
    private static final Kind[] KINDS = Kind.values();
    private static final Map<String, Kind> BY_ID = new java.util.HashMap<>();
    static { for (Kind kind : KINDS) BY_ID.put(kind.id, kind); }

    // Only correlation of current native events lives here, never progress. No value references its player/world.
    private static final Map<ServerPlayer, Contact> CONTACTS = new WeakHashMap<>();
    private static final class Contact {
        long impactAt = Long.MIN_VALUE, arrowAt = Long.MIN_VALUE, pushAt = Long.MIN_VALUE;
        int projectile, sensed, previous;
    }
    private TenShadowsCountermeasures() {}

    private static Contact contact(ServerPlayer player) { return CONTACTS.computeIfAbsent(player, ignored -> new Contact()); }

    @Nullable
    private static CompoundTag state(ServerPlayer player) {
        return player.getPersistentData().get(Player.PERSISTED_NBT_TAG) instanceof CompoundTag kept
                && kept.get(KEY) instanceof CompoundTag data ? data : null;
    }

    private static CompoundTag create(ServerPlayer player) {
        CompoundTag root = player.getPersistentData(), kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag data = new CompoundTag();
        kept.put(KEY, data);
        root.put(Player.PERSISTED_NBT_TAG, kept); // Forge's player respawn copy includes this compound.
        return data;
    }

    private static boolean knows(@Nullable CompoundTag data, Kind kind) {
        if (data != null && data.get(ORDER) instanceof ListTag list) {
            for (int i = 0; i < Math.min(list.size(), CAPACITY); i++) if (kind.id.equals(list.getString(i))) return true;
        }
        return false;
    }

    /** One candidate, no deadline. Only completing the candidate can evict a mastered response. */
    private static boolean learn(ServerPlayer player, Kind kind) {
        CompoundTag data = state(player);
        if (knows(data, kind)) return false; // In particular: no reordering and no interruption of a different study.
        if (data == null) data = create(player);
        int previous = kind.id.equals(data.getString(STUDY)) ? Math.max(0, data.getInt(UNITS)) : 0;
        if (previous < kind.goal - 1) {
            if (previous == 0) data.putString(STUDY, kind.id);
            data.putInt(UNITS, previous + 1);
            return false;
        }
        ListTag ordered = data.getList(ORDER, Tag.TAG_STRING);
        while (ordered.size() >= CAPACITY) ordered.remove(0);
        ordered.add(StringTag.valueOf(kind.id));
        data.put(ORDER, ordered);
        data.remove(STUDY);
        data.remove(UNITS);
        TenShadowsWheelSync.pulse(player, player.level().getGameTime());
        return true;
    }

    private static double pushBonus(@Nullable CompoundTag data) {
        if (knows(data, Kind.PUSH)) return .5D;
        // Progressive resistance in a free slot. A sixth, still-unlearned phenomenon gives no extra power.
        if (data == null || !Kind.PUSH.id.equals(data.getString(STUDY))
                || data.get(ORDER) instanceof ListTag list && list.size() >= CAPACITY) return 0;
        return .1D * Math.min(Kind.PUSH.goal - 1, Math.max(0, data.getInt(UNITS)));
    }

    public static void syncResistance(ServerPlayer player) {
        CompoundTag data = state(player);
        if (data == null) return;
        var attribute = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (attribute == null) return;
        double wanted = ShadowBinding.available(player) ? pushBonus(data) : 0;
        var old = attribute.getModifier(RESISTANCE);
        if (old != null) {
            if (old.getAmount() == wanted) return;
            attribute.removeModifier(RESISTANCE);
        }
        if (wanted > 0) attribute.addTransientModifier(new AttributeModifier(RESISTANCE, "Learned knockback resistance",
                wanted, AttributeModifier.Operation.ADDITION));
    }

    public static boolean arrow(Entity shot) {
        // Tipped arrows share ARROW. Tridents and spell projectiles are not arrows merely by inheritance.
        return shot.getType() == EntityType.ARROW || shot.getType() == EntityType.SPECTRAL_ARROW;
    }

    /** Called only for a real, non-skipped entity collision. Stop a mastered arrow before its native onHit. */
    public static boolean interceptArrow(ServerPlayer player, Entity shot) {
        if (!ShadowBinding.available(player) || !arrow(shot)) return false;
        if (knows(state(player), Kind.ARROW)) return true;
        Contact c = contact(player);
        c.impactAt = player.level().getGameTime();
        c.projectile = shot.getId();
        return false;
    }

    public static void attack(ServerPlayer player, DamageSource source, float amount) {
        Contact c = CONTACTS.get(player);
        if (c == null) return;
        // A new attack can produce its own push even in the same tick. Enchantment + native hurt push is one blow.
        c.pushAt = c.arrowAt = Long.MIN_VALUE;
        if (c.impactAt == player.level().getGameTime() && source.getDirectEntity() != null
                && c.projectile == source.getDirectEntity().getId() && (amount <= 0 || !player.isDamageSourceBlocked(source))) {
            bodyHit(player, source);
        }
    }

    /** Also reached when a mod suppresses/partially absorbs a predicted vanilla shield block. */
    public static void bodyHit(ServerPlayer player, DamageSource source) {
        Contact c = CONTACTS.get(player);
        long now = player.level().getGameTime();
        Entity shot = source.getDirectEntity();
        if (c == null || c.impactAt != now || shot == null || shot.getId() != c.projectile || !arrow(shot)
                || !ShadowBinding.available(player)) return;
        c.impactAt = Long.MIN_VALUE;
        c.arrowAt = now; // A secondary push from this same arrow must not replace the arrow study it just started.
        CompoundTag tag = shot.getPersistentData();
        if (tag.hasUUID(LAST_BODY) && tag.getUUID(LAST_BODY).equals(player.getUUID())) return;
        tag.putUUID(LAST_BODY, player.getUUID());
        learn(player, Kind.ARROW);
        syncResistance(player);
    }

    public static void push(ServerPlayer player, float raw, double x, double z) {
        syncResistance(player); // Vanilla will use the *previous* layer for the impulse which earns the next one.
        if (!ShadowBinding.available(player) || !(raw > 0) || !Float.isFinite(raw)) return;
        double strength = raw * (1 - player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        double length = Math.sqrt(x * x + z * z);
        if (!(strength > 0) || !Double.isFinite(length)) return;
        Vec3 v = player.getDeltaMovement();
        double nx = length < 1.0E-4D ? 0 : x / length, nz = length < 1.0E-4D ? 0 : z / length;
        if (v.x * .5D - nx * strength == v.x && v.z * .5D - nz * strength == v.z
                && (!player.onGround() || Math.min(.4D, v.y * .5D + strength) == v.y)) return;
        Contact c = contact(player);
        long now = player.level().getGameTime();
        if (c.pushAt != now && c.arrowAt != now) {
            c.pushAt = now;
            learn(player, Kind.PUSH);
        }
    }

    /** Native explosion strength after blast protection, before both velocity application and the player packet. */
    public static double blast(ServerPlayer player, double impulse) {
        if (!(impulse > 0) || !Double.isFinite(impulse) || !ShadowBinding.available(player)) return impulse;
        double before = pushBonus(state(player));
        learn(player, Kind.PUSH);
        syncResistance(player);
        return impulse * (1 - before);
    }

    public static boolean stopsIgnition(ServerPlayer player) {
        return ShadowBinding.available(player) && knows(state(player), Kind.FIRE);
    }

    static boolean mastered(ServerPlayer player, Kind kind) { return knows(state(player), kind); }

    private static int rank(@Nullable CompoundTag data, Kind kind) {
        if (knows(data, kind)) return 5;
        if (data == null || !kind.id.equals(data.getString(STUDY))
                || data.get(ORDER) instanceof ListTag list && list.size() >= CAPACITY) return 0;
        return Math.min(4, Math.max(0, data.getInt(UNITS)) / (kind.goal / 5));
    }

    static int motionCode(ServerPlayer player) {
        var data = state(player);
        return rank(data, Kind.LEVITATE) | (knows(data, Kind.TERRAIN) ? TenShadowsMotionSync.DRAG : 0)
                | (rank(data, Kind.DROWN) << TenShadowsMotionSync.BREATH_SHIFT);
    }

    static void sensed(ServerPlayer player, Kind kind) { contact(player).sensed |= kind.bit; }
    static void choke(ServerPlayer player) { learn(player, Kind.DROWN); }

    private static void advanceExposure(ServerPlayer player, Contact c) {
        int active = c.sensed, fresh = active & ~c.previous;
        c.sensed = 0;
        c.previous = active;
        if (active == 0) return;
        var data = state(player);
        if (data != null && data.get(ORDER) instanceof ListTag order) {
            for (int i = 0; i < Math.min(CAPACITY, order.size()); i++) {
                Kind k = BY_ID.get(order.getString(i));
                if (k != null) active &= ~k.bit;
            }
        }
        fresh &= active;
        Kind current = data == null ? null : BY_ID.get(data.getString(STUDY));
        int same = current == null ? 0 : current.bit & active;
        // A genuinely new exposure may switch study. Ongoing overlaps cannot alternate the one slot
        // every tick. Simultaneous onsets prefer the saved candidate, then stable declaration order.
        int pick = fresh != 0 ? ((fresh & same) != 0 ? same : fresh) : current == null ? active : same;
        if (pick != 0) {
            Kind studied = KINDS[Integer.numberOfTrailingZeros(pick)];
            if (learn(player, studied) && studied == Kind.FIRE) player.clearFire();
        }
    }

    public static void equipment(ServerPlayer player) {
        syncResistance(player);
        boolean wearing = ShadowBinding.available(player);
        TenShadowsMotionSync.publish(player, wearing ? motionCode(player) : 0);
        if (!wearing) {
            TenShadowsWheelSync.discardPose(player);
            Contact c = CONTACTS.get(player);
            if (c != null) c.sensed = c.previous = 0;
        } else {
            TenShadowsEnvironment.restoreFloor(player);
            TenShadowsStatusResponses.clearLift(player);
            if (player.isOnFire() && mastered(player, Kind.FIRE)) player.clearFire();
        }
    }

    public static void startTick(ServerPlayer player) {
        equipment(player);
        if (!ShadowBinding.available(player)) return;
        // Include the final active tick of an effect before vanilla decrements its duration.
        int mask = TenShadowsStatusResponses.active(player);
        if (player.isOnFire()) mask |= Kind.FIRE.bit;
        if (mask != 0) contact(player).sensed |= mask;
    }

    public static void endTick(ServerPlayer player) {
        Contact c = CONTACTS.get(player);
        if (c != null && ShadowBinding.available(player)) advanceExposure(player, c);
        equipment(player);
    }

    public static void leave(ServerPlayer player) {
        CONTACTS.remove(player);
        TenShadowsWheelSync.discardPose(player);
    }
}
