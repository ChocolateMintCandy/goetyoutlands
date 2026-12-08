package com.mint.goetyoutlands.client;

import com.mint.goetyoutlands.Register.ShadowMenus;
import com.mint.goetyoutlands.api.client.ArmorAbilityKeyEvent;
import com.mint.goetyoutlands.client.gui.ShadowRosterScreen;
import com.mint.goetyoutlands.common.shadow.ShadowBinding;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class ShadowBindingClient {
    private ShadowBindingClient() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void useShadowBinding(ArmorAbilityKeyEvent event) {
        if (!ShadowBinding.available(event.player())) return;
        String command = event.sneaking() ? "goety_outlands shadow roster" : "goety_outlands shadow bind";
        if (event.player().connection.sendUnsignedCommand(command)) event.setCanceled(true);
    }

    @Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent public static void screen(FMLClientSetupEvent event) {
            event.enqueueWork(() -> MenuScreens.register(ShadowMenus.ROSTER.get(), ShadowRosterScreen::new));
        }
    }
}
