package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.api.entities.ally.IServant;
import com.mojang.logging.LogUtils;
import java.util.Locale;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** A bounded outfit/variant template, not a second copy of a servant's saved entity. */
@ApiStatus.Internal
public final class ShadowSnapshot {
    private static final int LIMIT = 64 * 1024;
    private static final String SOURCE_HEALTH = "OutlandsSourceMaxHealth";
    private static final Set<String> STRUCTURED = Set.of("ArmorItems", "HandItems", "VillagerData", "SummonList", "Patterns");
    private static final Set<String> TRAITS = Set.of("CustomName", "LeftHanded", "Age", "IsBaby", "Sheared",
            "SittingPose", "MultiShot", "AttackSpeed", "HasAlternate", "SpawnUndeadIdle", "Upgraded", "Size", "Saddled");
    private final CompoundTag data;

    private ShadowSnapshot(CompoundTag data) { this.data = data; }

    @Nullable
    public static ShadowSnapshot capture(LivingEntity original) {
        try {
            CompoundTag source = original.saveWithoutId(new CompoundTag());
            source.putFloat(SOURCE_HEALTH, original.getMaxHealth());
            return read(source);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Could not capture shadow appearance for {}", original.getType(), ex);
            return null;
        }
    }

    @Nullable
    public static ShadowSnapshot read(CompoundTag input) {
        CompoundTag kept = new CompoundTag();
        for (String key : input.getAllKeys()) {
            Tag value = input.get(key);
            if (value == null) continue;
            // Never load arbitrary UUIDs, passengers, containers, capabilities, effects, commands or targets.
            String k = key.toLowerCase(Locale.ROOT);
            boolean trait = (value instanceof NumericTag || value instanceof StringTag) && (TRAITS.contains(key)
                    || k.contains("variant") || k.contains("attunement") || k.contains("color") || k.contains("colour")
                    || k.endsWith("level") || k.endsWith("type") || k.endsWith("skin") || k.endsWith("pattern")
                    || k.endsWith("texture") || k.endsWith("style") || k.endsWith("form"));
            if (STRUCTURED.contains(key) || trait) {
                if (value.sizeInBytes() > LIMIT) return null;
                kept.put(key, value.copy());
            }
        }
        float health = input.getFloat(SOURCE_HEALTH);
        if (health > 0 && Float.isFinite(health)) kept.putFloat(SOURCE_HEALTH, health);
        return kept.sizeInBytes() <= LIMIT ? new ShadowSnapshot(kept) : null;
    }

    public CompoundTag save() { return data.copy(); }
    float sourceHealth() { return data.getFloat(SOURCE_HEALTH); }

    @Nullable
    LivingEntity create(Level level, ResourceLocation type, double x, double y, double z, float yaw) {
        try {
            EntityType<?> factory = EntityType.byString(type.toString()).orElse(null);
            if (factory == null) return null; // e.g. an optional mod was uninstalled
            Entity entity = factory.create(level);
            if (!(entity instanceof LivingEntity living) || !(entity instanceof IServant)) return null;
            living.moveTo(x, y, z, yaw, 0);
            CompoundTag defaults = living.saveWithoutId(new CompoundTag());
            defaults.merge(data);
            defaults.remove(SOURCE_HEALTH); // A roster measurement, not saved entity state.
            living.load(defaults);
            living.moveTo(x, y, z, yaw, 0);
            living.yBodyRot = living.yBodyRotO = living.yHeadRot = living.yHeadRotO = yaw;
            living.setHealth(living.getMaxHealth());
            living.refreshDimensions();
            return living;
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Skipping incompatible shadow appearance {}", type, ex);
            return null;
        }
    }

    @Override public boolean equals(Object other) { return other instanceof ShadowSnapshot s && data.equals(s.data); }
    @Override public int hashCode() { return data.hashCode(); }
}
