package com.mint.goetyoutlands.common.shadow;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;

import java.util.UUID;

/** Server-thread state of the wearer, never of the armor stack or the roster. */
@ApiStatus.Internal
public final class ShadowCombatState {
    static final int DISENGAGE_TICKS = 30 * SharedConstants.TICKS_PER_SECOND;
    private static final int DEFEAT_TICKS = 15 * SharedConstants.TICKS_PER_SECOND;
    private static final String COMBAT_UNTIL = goety_outlands.MOD_ID + ":shadow_combat_until";
    private static final String DEFEATS = goety_outlands.MOD_ID + ":shadow_defeats";
    private static final String UNTIL = "Until", ID_HIGH = "ServantMost", ID_LOW = "ServantLeast";

    private ShadowCombatState() {}

    private static long now(ServerPlayer owner) {
        return owner.serverLevel().getServer().overworld().getGameTime();
    }

    static void recordHit(ServerPlayer owner) {
        owner.getPersistentData().putLong(COMBAT_UNTIL, now(owner) + DISENGAGE_TICKS);
    }

    static void leaveCombat(ServerPlayer owner) {
        owner.getPersistentData().remove(COMBAT_UNTIL);
    }

    public static boolean isInCombat(ServerPlayer owner) {
        return owner.getPersistentData().getLong(COMBAT_UNTIL) > now(owner) && ShadowBinding.available(owner);
    }

    /** The future projection death handler supplies the bound original's UUID, not the projection's.
     * Do not call for despawn, a real servant, or a summoned descendant. */
    public static void recordMainShadowDefeat(ServerPlayer owner, UUID boundServantId) {
        CompoundTag data = owner.getPersistentData();
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        ListTag rows = kept.getList(DEFEATS, Tag.TAG_COMPOUND);
        long tick = now(owner);
        prune(rows, tick);
        if (isCooling(rows, boundServantId, tick)) return;
        CompoundTag row = new CompoundTag();
        row.putLong(ID_HIGH, boundServantId.getMostSignificantBits());
        row.putLong(ID_LOW, boundServantId.getLeastSignificantBits());
        row.putLong(UNTIL, tick + DEFEAT_TICKS);
        rows.add(row);
        // Keep only defeat deadlines across respawn/relogin; neither is a way to reset a cooldown.
        kept.put(DEFEATS, rows);
        data.put(Player.PERSISTED_NBT_TAG, kept);
    }

    public static boolean isOnDefeatCooldown(ServerPlayer owner, UUID boundServantId) {
        return owner.getPersistentData().get(Player.PERSISTED_NBT_TAG) instanceof CompoundTag kept
                && kept.get(DEFEATS) instanceof ListTag rows && isCooling(rows, boundServantId, now(owner));
    }

    private static boolean isCooling(ListTag rows, UUID id, long tick) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            CompoundTag row = rows.getCompound(i);
            if (row.getLong(UNTIL) <= tick) break;
            if (row.getLong(ID_HIGH) == id.getMostSignificantBits() && row.getLong(ID_LOW) == id.getLeastSignificantBits()) return true;
        }
        return false;
    }

    // All deadlines have the same duration and are appended in world-tick order.
    private static void prune(ListTag rows, long tick) {
        while (!rows.isEmpty() && rows.getCompound(0).getLong(UNTIL) <= tick) rows.remove(0);
    }

    static void tick(ServerPlayer owner) {
        CompoundTag data = owner.getPersistentData();
        long tick = now(owner), end = data.getLong(COMBAT_UNTIL);
        if (end != 0 && (end <= tick || !ShadowBinding.available(owner))) data.remove(COMBAT_UNTIL);
        if (data.get(Player.PERSISTED_NBT_TAG) instanceof CompoundTag kept && kept.get(DEFEATS) instanceof ListTag rows) {
            prune(rows, tick);
            if (rows.isEmpty()) kept.remove(DEFEATS);
        }
    }
}
