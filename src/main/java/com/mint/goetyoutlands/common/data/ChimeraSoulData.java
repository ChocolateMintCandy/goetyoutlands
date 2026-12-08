package com.mint.goetyoutlands.common.data;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.common.entity.WildenChimeraServant;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One outstanding life per servant. The item is a receipt, not an entity NBT container. */
public final class ChimeraSoulData extends SavedData {
    public static final int REVIVAL_DELAY_TICKS = 60 * 20;
    public static final String REVIVE_AT = "ReviveAt";
    public static final String OWNER_NAME = "owner_name";

    private final Map<UUID, CompoundTag> souls = new HashMap<>();
    private final SetMultimap<UUID, UUID> undelivered = HashMultimap.create();

    public static ChimeraSoulData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(ChimeraSoulData::load,
                ChimeraSoulData::new, "goety_outlands_chimera_souls");
    }

    public static void returnSoul(ServerLevel level, WildenChimeraServant servant) {
        UUID owner = servant.getOwnerId();
        if (owner == null) return;
        var server = level.getServer();
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        // In particular for old saves: an unresolved owner UUID may be a mob, not an offline player.
        if (player == null && !Files.isRegularFile(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(owner + ".dat"))) return;
        ChimeraSoulData data = get(level);
        UUID id = servant.getUUID();
        if (data.souls.containsKey(id)) return;
        CompoundTag soul = new CompoundTag();
        soul.putUUID("Chimera", id);
        soul.putUUID("Owner", owner);
        soul.putUUID("Seal", UUID.randomUUID());
        soul.putLong(REVIVE_AT, server.overworld().getGameTime() + REVIVAL_DELAY_TICKS);
        if (servant.hasCustomName()) soul.putString("Name", Component.Serializer.toJson(servant.getCustomName()));
        servant.writeSoulTraits(soul);
        data.souls.put(id, soul);
        data.undelivered.put(owner, id);
        data.setDirty();
        if (player != null) data.deliver(player);
    }

    public void deliver(ServerPlayer player) {
        UUID owner = player.getUUID();
        if (!undelivered.containsKey(owner) || !player.isAlive()) return;
        var it = undelivered.get(owner).iterator();
        while (it.hasNext() && player.getInventory().getFreeSlot() >= 0) {
            CompoundTag soul = souls.get(it.next());
            ItemStack seal = new ItemStack(ModItems.CHIMERA_SOUL_RELIC.get());
            CompoundTag tag = seal.getOrCreateTag();
            tag.putUUID("Chimera", soul.getUUID("Chimera"));
            tag.putUUID("Seal", soul.getUUID("Seal"));
            writeDisplay(tag, soul, player);
            if (soul.contains("Name")) tag.putString("Name", soul.getString("Name"));
            if (!player.getInventory().add(seal)) break;
            it.remove();
            setDirty();
        }
    }

    // This snapshot is for display only. Redemption always checks the world record.
    private static void writeDisplay(CompoundTag receipt, CompoundTag soul, ServerPlayer owner) {
        receipt.putString(OWNER_NAME, owner.getGameProfile().getName());
        receipt.putLong(REVIVE_AT, soul.getLong(REVIVE_AT));
    }

    public void restoreSealDisplay(ServerPlayer holder, ItemStack seal) {
        CompoundTag soul = find(holder.getUUID(), seal);
        if (soul != null) writeDisplay(seal.getOrCreateTag(), soul, holder);
    }

    @Nullable
    public CompoundTag find(UUID owner, ItemStack seal) {
        CompoundTag tag = seal.getTag();
        if (tag == null || !tag.hasUUID("Chimera") || !tag.hasUUID("Seal")) return null;
        UUID id = tag.getUUID("Chimera");
        CompoundTag soul = souls.get(id);
        if (soul == null || !owner.equals(soul.getUUID("Owner")) || undelivered.containsEntry(owner, id)
                || !tag.getUUID("Seal").equals(soul.getUUID("Seal"))) return null;
        return soul;
    }

    @Nullable
    public CompoundTag findReadyToRevive(ServerPlayer player, ItemStack seal) {
        CompoundTag soul = find(player.getUUID(), seal);
        // Older soul records have no deadline (getLong returns zero).
        if (soul == null || player.serverLevel().getServer().overworld().getGameTime() < soul.getLong(REVIVE_AT)) return null;
        return soul;
    }

    public void redeemed(UUID id) {
        souls.remove(id);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (var entry : souls.entrySet()) {
            CompoundTag row = entry.getValue().copy();
            row.putBoolean("Pending", undelivered.containsEntry(row.getUUID("Owner"), entry.getKey()));
            list.add(row);
        }
        tag.put("Souls", list);
        return tag;
    }

    private static ChimeraSoulData load(CompoundTag tag) {
        ChimeraSoulData data = new ChimeraSoulData();
        for (Tag entry : tag.getList("Souls", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (!row.hasUUID("Chimera") || !row.hasUUID("Owner") || !row.hasUUID("Seal")) continue;
            UUID id = row.getUUID("Chimera");
            data.souls.put(id, row);
            if (row.getBoolean("Pending")) data.undelivered.put(row.getUUID("Owner"), id);
        }
        return data;
    }
}
