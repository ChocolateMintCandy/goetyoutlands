package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.common.menu.ShadowRosterMenu;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ShadowMenus {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, goety_outlands.MOD_ID);
    public static final RegistryObject<MenuType<ShadowRosterMenu>> ROSTER = MENUS.register("shadow_roster", () -> IForgeMenuType.create(ShadowRosterMenu::fromNetwork));
    private ShadowMenus() {}

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
