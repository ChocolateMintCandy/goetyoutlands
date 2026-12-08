package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.common.menu.ShadowRosterMenu;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShadowMenus {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, goety_outlands.MOD_ID);
    public static final RegistryObject<MenuType<ShadowRosterMenu>> ROSTER = MENUS.register("shadow_roster", () -> IForgeMenuType.create(ShadowRosterMenu::fromNetwork));
    private ShadowMenus() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        MENUS.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
