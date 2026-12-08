package com.mint.goetyoutlands.common.shadow;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mint.goetyoutlands.Register.TenShadowsWheelSync;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Server-thread only. Nothing is written to the armor, roster or player save. */
@ApiStatus.Internal
public final class TenShadowsAdaptation {
    private static final int MAX_LAYERS = 5, PERCENT_PER_LAYER = 10;
    private static final int IDLE_TICKS = 20 * SharedConstants.TICKS_PER_SECOND;
    // At most one entry per active wearer; state has no back-reference to the player or level.
    private static final Map<ServerPlayer, TenShadowsAdaptation> ACTIVE = new WeakHashMap<>();
    private final Map<ResourceKey<DamageType>, Integer> layers = new HashMap<>();
    @Nullable private Cache<DamageType, Integer> anonymous;
    private long until;

    private TenShadowsAdaptation() {}

    @Nullable
    private static ResourceKey<DamageType> key(ServerPlayer player, DamageSource source) {
        var key = source.typeHolder().unwrapKey();
        if (key.isPresent()) return key.get();
        return player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getResourceKey(source.type()).orElse(null);
    }

    private int count(@Nullable ResourceKey<DamageType> key, DamageType type) {
        if (key != null) return layers.getOrDefault(key, 0);
        Integer n = anonymous == null ? null : anonymous.getIfPresent(type);
        return n == null ? 0 : n;
    }

    @Nullable
    private static TenShadowsAdaptation current(ServerPlayer player, long now) {
        var state = ACTIVE.get(player);
        if (state != null && now >= state.until) {
            clear(player);
            return null;
        }
        return state;
    }

    public static int extraPercent(ServerPlayer player, DamageSource source) {
        var state = current(player, player.level().getGameTime());
        return state == null ? 0 : PERCENT_PER_LAYER * state.count(key(player, source), source.type());
    }

    public static void recordDamage(ServerPlayer player, DamageSource source) {
        long now = player.level().getGameTime();
        var state = current(player, now);
        if (state == null) {
            state = new TenShadowsAdaptation();
            ACTIVE.put(player, state);
        }
        state.until = now + IDLE_TICKS;
        var key = key(player, source);
        int n = state.count(key, source.type());
        if (n == MAX_LAYERS) return;
        if (key != null) {
            state.layers.put(key, n + 1); // Bounded by the world's damage-type registry, including datapacks.
        } else {
            // Some mods construct non-registry holders. Compare their actual type, never just a death-message ID.
            if (state.anonymous == null) state.anonymous = CacheBuilder.newBuilder().maximumSize(256).build();
            state.anonymous.put(source.type(), n + 1);
        }
        TenShadowsWheelSync.pulse(player, now);
    }

    public static void tick(ServerPlayer player) {
        var state = ACTIVE.get(player);
        if (state != null && (player.level().getGameTime() >= state.until || !ShadowBinding.available(player))) clear(player);
    }

    public static void clear(ServerPlayer player) {
        if (ACTIVE.remove(player) != null) TenShadowsWheelSync.clear(player);
    }
}
