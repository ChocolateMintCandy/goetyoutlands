package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.mint.goetyoutlands.common.shadow.TenShadowsCountermeasures.Kind;
import java.util.ArrayList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public final class TenShadowsStatusResponses {
    // Evaluated on first use in a running world, never in mod construction.
    private static final class Effects {
        static final MobEffect[] TYPES = {MobEffects.POISON, MobEffects.WITHER, MobEffects.LEVITATION,
                MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.DIG_SLOWDOWN,
                MobEffects.BLINDNESS, MobEffects.DARKNESS, GoetyEffects.STUNNED.get(), GoetyEffects.TANGLED.get()};
        static final Kind[] KINDS = {Kind.POISON, Kind.WITHER, Kind.LEVITATE, Kind.SLOW, Kind.WEAK,
                Kind.FATIGUE, Kind.BLIND, Kind.DARK, Kind.STUN, Kind.TANGLE};
    }
    private TenShadowsStatusResponses() {}

    static int active(ServerPlayer player) {
        if (player.getActiveEffectsMap().isEmpty()) return 0;
        int mask = 0;
        for (int i = 0; i < Effects.TYPES.length; i++) {
            // Levitation can be present underwater, while riding or gliding without controlling travel.
            // Its actual land-travel branch reports exposure instead of sampling that status icon.
            if (Effects.KINDS[i] == Kind.LEVITATE) continue;
            var effect = player.getEffect(Effects.TYPES[i]);
            if (effect != null && (effect.isInfiniteDuration() || effect.getDuration() > 0)) mask |= Effects.KINDS[i].bit;
        }
        return mask;
    }

    public static boolean stopsLift(ServerPlayer player) {
        return ShadowBinding.available(player) && TenShadowsCountermeasures.mastered(player, Kind.LEVITATE);
    }

    static void clearLift(ServerPlayer player) {
        if (player.hasEffect(MobEffects.LEVITATION) && TenShadowsCountermeasures.mastered(player, Kind.LEVITATE)) player.removeEffect(MobEffects.LEVITATION);
    }

    public interface Tail { @Nullable MobEffectInstance outlands$hiddenEffect(); }

    public static MobEffectInstance incoming(ServerPlayer player, MobEffectInstance raw) {
        if (!ShadowBinding.available(player) || raw.getDuration() <= 1 && ((Tail)raw).outlands$hiddenEffect() == null) return raw;
        MobEffect type = raw.getEffect();
        if (type == MobEffects.LEVITATION || player.getEffect(type) == raw) return raw;
        for (int i = 0; i < Effects.TYPES.length; i++) {
            if (type == Effects.TYPES[i]) return TenShadowsCountermeasures.mastered(player, Effects.KINDS[i]) ? copy(raw) : raw;
        }
        return raw;
    }

    // Change only incoming durations, before vanilla merges effects. Never mutate a potion's shared template
    // or serialize the amplifier through the vanilla byte-sized NBT field (amplifiers above 127 would change).
    private static MobEffectInstance copy(MobEffectInstance raw) {
        var hidden = ((Tail)raw).outlands$hiddenEffect();
        var fade = raw.getFactorData().flatMap(f -> MobEffectInstance.FactorData.CODEC.encodeStart(NbtOps.INSTANCE, f)
                .flatMap(nbt -> MobEffectInstance.FactorData.CODEC.parse(NbtOps.INSTANCE, nbt)).result());
        int duration = raw.getDuration();
        var copy = new MobEffectInstance(raw.getEffect(), duration > 1 ? duration / 2 : duration, raw.getAmplifier(),
                raw.isAmbient(), raw.isVisible(), raw.showIcon(), hidden == null ? null : copy(hidden), fade);
        copy.setCurativeItems(new ArrayList<>(raw.getCurativeItems()));
        return copy;
    }
}
