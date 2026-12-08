package com.mint.goetyoutlands.common.shadow;

import com.mint.goetyoutlands.Register.TenShadowsMotionSync;
import com.mint.goetyoutlands.common.shadow.TenShadowsCountermeasures.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingDrownEvent;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class TenShadowsEnvironment {
    private static final Vec3 WEB = new Vec3(.25, (double).05F, .25), BUSH = new Vec3((double).8F, .75, (double).8F);
    private static final Vec3 LIGHT_WEB = ease(WEB), LIGHT_BUSH = ease(BUSH);
    private TenShadowsEnvironment() {}

    private static int code(Player player) {
        return player instanceof ServerPlayer server ? TenShadowsCountermeasures.motionCode(server) : TenShadowsMotionSync.read(player);
    }

    private static double halfDrag(double value) { return value < 1 ? value + (1 - value) * .5 : value; }
    private static Vec3 ease(Vec3 raw) { return new Vec3(halfDrag(raw.x), halfDrag(raw.y), halfDrag(raw.z)); }

    public static Vec3 drag(Player player, BlockState block, Vec3 raw) {
        if (!(block.is(Blocks.COBWEB) || block.is(Blocks.SWEET_BERRY_BUSH)) || !ShadowBinding.available(player)
                || !(raw.x < 1 || raw.y < 1 || raw.z < 1)) return raw;
        if (player instanceof ServerPlayer server) TenShadowsCountermeasures.sensed(server, Kind.TERRAIN);
        if ((code(player) & TenShadowsMotionSync.DRAG) == 0) return raw;
        if (raw.equals(WEB)) return LIGHT_WEB;
        if (raw.equals(BUSH)) return LIGHT_BUSH;
        return ease(raw); // Respect a nonstandard multiplier supplied by another mod on these exact blocks.
    }

    public static int freeze(ServerPlayer player, int ticks) {
        if (ticks <= 0 || !ShadowBinding.available(player)) return ticks;
        if (player.isInPowderSnow && player.canFreeze() && ticks >= player.getTicksFrozen()) {
            TenShadowsCountermeasures.sensed(player, Kind.FREEZE);
        }
        return TenShadowsCountermeasures.mastered(player, Kind.FREEZE) ? 0 : ticks;
    }

    public static double lift(Player player, double vanilla) {
        if (player.getAbilities().flying || player.isPassenger() || !ShadowBinding.available(player)) return vanilla;
        if (player instanceof ServerPlayer server) TenShadowsCountermeasures.sensed(server, Kind.LEVITATE);
        return vanilla * (5 - (code(player) & TenShadowsMotionSync.LIFT_MASK)) / 5;
    }

    private static int lastBubble(Player player) { return Math.max(1, (int)Math.ceil(player.getMaxAirSupply() / 10.0)); }

    static void restoreFloor(ServerPlayer player) {
        if (player.getTicksFrozen() > 0 && TenShadowsCountermeasures.mastered(player, Kind.FREEZE)) player.setTicksFrozen(0);
        if (player.getAirSupply() < lastBubble(player) && player.isEyeInFluid(FluidTags.WATER)
                && TenShadowsCountermeasures.mastered(player, Kind.DROWN)) player.setAirSupply(lastBubble(player));
    }

    public static void breathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.canBreathe() || !player.isEyeInFluid(FluidTags.WATER)
                || !ShadowBinding.available(player)) return;
        int rank = code(player) >> TenShadowsMotionSync.BREATH_SHIFT, amount = event.getConsumeAirAmount();
        if (rank == 5) {
            int floor = lastBubble(player);
            if (player.getAirSupply() < floor) player.setAirSupply(floor);
            event.setConsumeAirAmount(Math.min(amount, player.getAirSupply() - floor));
        } else if (rank > 0 && amount > 0) {
            long scaled = (long)amount * (5 - rank);
            event.setConsumeAirAmount((int)(scaled / 5) + (Math.floorMod(player.tickCount, 5) < scaled % 5 ? 1 : 0));
        }
    }

    public static void drown(LivingDrownEvent event) {
        if (event.isDrowning() && event.getEntity() instanceof ServerPlayer player && ShadowBinding.available(player)
                && player.getAirSupply() <= 0 && player.isEyeInFluid(FluidTags.WATER) && !player.getAbilities().invulnerable
                && !MobEffectUtil.hasWaterBreathing(player)) TenShadowsCountermeasures.choke(player);
    }
}
