package com.mint.goetyoutlands.event;

import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.common.data.ChimeraSoulData;
import com.mint.goetyoutlands.common.item.ChimeraSoulRelic;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class ChimeraSoulEvents {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!ModItems.CHIMERA_SOUL_RELIC.isPresent() || !event.getItemStack().is(ModItems.CHIMERA_SOUL_RELIC.get())
                || !(event.getTarget() instanceof LivingEntity target)) return;
        // Run before the servant's ordinary right-click commands, but respect cancelled interactions.
        boolean success = event.getLevel().isClientSide || event.getEntity() instanceof ServerPlayer player
                && ChimeraSoulRelic.revive(player, target, event.getItemStack());
        event.setCancellationResult(success ? InteractionResult.sidedSuccess(event.getLevel().isClientSide) : InteractionResult.FAIL);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ModItems.CHIMERA_SOUL_RELIC.isPresent() && event.getEntity() instanceof ServerPlayer player)
            ChimeraSoulData.get(player.serverLevel()).deliver(player);
    }

    @SubscribeEvent public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 20 == 0
                && ModItems.CHIMERA_SOUL_RELIC.isPresent()) ChimeraSoulData.get(player.serverLevel()).deliver(player);
    }

    private ChimeraSoulEvents() { }
}
