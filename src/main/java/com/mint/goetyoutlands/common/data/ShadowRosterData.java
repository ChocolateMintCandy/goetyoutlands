package com.mint.goetyoutlands.common.data;

import com.mint.goetyoutlands.common.shadow.ShadowSnapshot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;

public final class ShadowRosterData extends SavedData {
    public static final int PAGE_SIZE = 5;
    public static final int NAME_LIMIT = 128;
    public static final int MAX_SELECTED = 5;
    private final Map<UUID, Roster> rosters = new HashMap<>();
    // Death must also remove entries belonging to offline players, without scanning every roster.
    private final Map<UUID, Set<UUID>> ownersByOriginal = new HashMap<>();

    private static final class Roster {
        final Map<UUID, Entry> entries = new LinkedHashMap<>();
        final List<UUID> selected = new ArrayList<>(MAX_SELECTED);
        final Map<UUID, ShadowSnapshot> snapshots = new HashMap<>();
    }

    public enum SelectionResult { CHANGED, UNCHANGED, NOT_BOUND, FULL }

    public record Entry(UUID id, ResourceLocation type, String customName) {
        public Entry {
            if (customName.length() > NAME_LIMIT) {
                int end = Character.isHighSurrogate(customName.charAt(NAME_LIMIT - 1)) ? NAME_LIMIT - 1 : NAME_LIMIT;
                customName = customName.substring(0, end);
            }
        }

        public Component typeName() {
            return Component.translatable(Util.makeDescriptionId("entity", type));
        }

        public Component displayName() {
            return customName.isEmpty() ? typeName() : Component.literal(customName);
        }
    }

    public record Page(int index, int total, List<Entry> entries, Set<UUID> selected) {
        public Page {
            entries = List.copyOf(entries);
            selected = Set.copyOf(selected);
        }

        public static int pages(int total) {
            return 1 + Math.max(0, total - 1) / PAGE_SIZE;
        }
    }

    public static ShadowRosterData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                ShadowRosterData::load, ShadowRosterData::new, "goety_outlands_shadow_rosters");
    }

    public boolean add(UUID owner, LivingEntity servant) {
        Roster roster = rosters.computeIfAbsent(owner, ignored -> new Roster());
        UUID id = servant.getUUID();
        boolean added = !roster.entries.containsKey(id);
        if (added) {
            Component name = servant.getCustomName();
            roster.entries.put(id, new Entry(id, BuiltInRegistries.ENTITY_TYPE.getKey(servant.getType()),
                    name == null ? "" : name.getString()));
            ownersByOriginal.computeIfAbsent(id, ignored -> new HashSet<>()).add(owner);
            setDirty();
        }
        refresh(owner, servant);
        return added;
    }

    public boolean remove(UUID owner, UUID id) {
        Roster roster = rosters.get(owner);
        if (roster == null || roster.entries.remove(id) == null) return false;
        roster.selected.remove(id);
        roster.snapshots.remove(id);
        Set<UUID> owners = ownersByOriginal.get(id);
        if (owners != null && owners.remove(owner) && owners.isEmpty()) ownersByOriginal.remove(id);
        if (roster.entries.isEmpty()) rosters.remove(owner);
        setDirty();
        return true;
    }

    public Set<UUID> removeDeadOriginal(UUID id) {
        Set<UUID> owners = ownersByOriginal.remove(id);
        if (owners == null) return Set.of();
        for (UUID owner : owners) remove(owner, id);
        return owners;
    }

    public Entry selectedAt(UUID owner, int index) {
        Roster roster = rosters.get(owner);
        return roster == null || index >= roster.selected.size() ? null : roster.entries.get(roster.selected.get(index));
    }

    public boolean isSelected(UUID owner, UUID id) {
        Roster roster = rosters.get(owner);
        return roster != null && roster.selected.contains(id);
    }

    public boolean contains(UUID owner, UUID id) {
        Roster roster = rosters.get(owner);
        return roster != null && roster.entries.containsKey(id);
    }

    public ShadowSnapshot snapshot(UUID owner, UUID id) {
        Roster roster = rosters.get(owner);
        return roster == null ? null : roster.snapshots.get(id);
    }

    public ShadowSnapshot refresh(UUID owner, LivingEntity original) {
        Roster roster = rosters.get(owner);
        UUID id = original.getUUID();
        if (roster == null || !roster.entries.containsKey(id)) return null;
        ShadowSnapshot next = ShadowSnapshot.capture(original);
        if (next != null) {
            if (!next.equals(roster.snapshots.put(id, next))) setDirty();
        } else if (roster.snapshots.remove(id) != null) setDirty();
        return next;
    }

    public SelectionResult setSelected(UUID owner, UUID id, boolean select) {
        Roster roster = rosters.get(owner);
        if (roster == null || !roster.entries.containsKey(id)) return SelectionResult.NOT_BOUND;
        if (roster.selected.contains(id) == select) return SelectionResult.UNCHANGED;
        if (select) {
            if (roster.selected.size() >= MAX_SELECTED) return SelectionResult.FULL;
            // Maintain UI order on a selection change, not by scanning every binding on a combat tick.
            int position = 0;
            for (UUID displayed : roster.entries.keySet()) {
                if (id.equals(displayed)) break;
                if (roster.selected.contains(displayed)) position++;
            }
            roster.selected.add(position, id);
        } else {
            roster.selected.remove(id);
        }
        setDirty();
        return SelectionResult.CHANGED;
    }

    public Page page(UUID owner, int requested) {
        Roster roster = rosters.get(owner);
        if (roster == null) return new Page(0, 0, List.of(), Set.of());
        var entries = roster.entries;
        int index = Math.max(0, Math.min(requested, Page.pages(entries.size()) - 1));
        int skip = index * PAGE_SIZE;
        var result = new ArrayList<Entry>(PAGE_SIZE);
        for (Entry entry : entries.values()) {
            if (skip > 0) { skip--; continue; }
            result.add(entry);
            if (result.size() == PAGE_SIZE) break;
        }
        return new Page(index, entries.size(), result, Set.copyOf(roster.selected));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag rows = new ListTag();
        rosters.forEach((owner, roster) -> roster.entries.values().forEach(entry -> {
            CompoundTag row = new CompoundTag();
            row.putUUID("Player", owner);
            row.putUUID("Servant", entry.id());
            row.putString("Type", entry.type().toString());
            if (!entry.customName().isEmpty()) row.putString("Name", entry.customName());
            if (roster.selected.contains(entry.id())) row.putBoolean("Selected", true);
            ShadowSnapshot snapshot = roster.snapshots.get(entry.id());
            if (snapshot != null) row.put("Appearance", snapshot.save());
            rows.add(row);
        }));
        tag.put("Entries", rows);
        return tag;
    }

    private static ShadowRosterData load(CompoundTag tag) {
        ShadowRosterData data = new ShadowRosterData();
        ListTag rows = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag row = rows.getCompound(i);
            if (!row.hasUUID("Player") || !row.hasUUID("Servant") || !row.contains("Type", Tag.TAG_STRING)) continue;
            ResourceLocation type = ResourceLocation.tryParse(row.getString("Type"));
            if (type == null || type.getPath().isEmpty()) continue;
            UUID id = row.getUUID("Servant");
            Roster roster = data.rosters.computeIfAbsent(row.getUUID("Player"), ignored -> new Roster());
            if (roster.entries.putIfAbsent(id, new Entry(id, type, row.getString("Name"))) != null) continue;
            data.ownersByOriginal.computeIfAbsent(id, ignored -> new HashSet<>()).add(row.getUUID("Player"));
            if (row.getBoolean("Selected") && roster.selected.size() < MAX_SELECTED) roster.selected.add(id);
            if (row.contains("Appearance", Tag.TAG_COMPOUND)) {
                ShadowSnapshot snapshot = ShadowSnapshot.read(row.getCompound("Appearance"));
                if (snapshot != null) roster.snapshots.put(id, snapshot);
            }
        }
        return data;
    }
}
