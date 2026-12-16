package com.mint.goetyoutlands;

import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.Register.ModParticles;
import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.Register.ShadowMenus;
import com.mint.goetyoutlands.Register.TenShadowsMotionSync;
import com.mint.goetyoutlands.Register.TenShadowsWheelSync;
import com.mint.goetyoutlands.Register.goety_outlandsTab;
import com.mint.goetyoutlands.compat.ars.ArchmageArsCombat;
import com.mint.goetyoutlands.compat.ars.GoetySchoolGlyphs;
import com.mint.goetyoutlands.compat.ars.OtherworldlyTrialRitual;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(goety_outlands.MOD_ID)
public class goety_outlands
{
    // Define mod id in a common place for everything to reference
    public static final String MOD_ID = "goety_outlands";
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();


    public goety_outlands(FMLJavaModLoadingContext context)
    {
        IEventBus modEventBus = context.getModEventBus();

        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        if (hasArsNouveau()) {
            ModEntities.ARS_ENTITY_TYPES.register(modEventBus);
            ModItems.ARS_ITEMS.register(modEventBus);
            GoetySchoolGlyphs.register(modEventBus);
        }
        ModParticles.PARTICLES.register(modEventBus);
        ModSounds.SOUNDS.register(modEventBus);
        ShadowMenus.register(modEventBus);
        TenShadowsMotionSync.register(modEventBus);
        TenShadowsWheelSync.register(modEventBus);
        goety_outlandsTab.CREATIVE_MODE_TABS.register(modEventBus);

        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);

        // Register ourselves for server and other game events we are interested in
        MinecraftForge.EVENT_BUS.register(this);

        // Register the item to a creative tab
        modEventBus.addListener(this::addCreative);

        // Register our mod's ForgeConfigSpec so that Forge can create and load the config file for us
        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    public static boolean hasArsNouveau() {
        return ModList.get().isLoaded("ars_nouveau");
    }

    private void commonSetup(final FMLCommonSetupEvent event)
    {
        if (hasArsNouveau()) {
            OtherworldlyTrialRitual.register();
            event.enqueueWork(ArchmageArsCombat::registerDamageModifier);
        }

        // Some common setup code
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (Config.logDirtBlock)
            LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));

        LOGGER.info(Config.magicNumberIntroduction + Config.magicNumber);

        Config.items.forEach((item) -> LOGGER.info("ITEM >> {}", item.toString()));
    }

    // Add the example block item to the building blocks tab
    private void addCreative(BuildCreativeModeTabContentsEvent event)
    {

    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event)
    {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents
    {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event)
        {
            // Some client setup code
            LOGGER.info("HELLO FROM CLIENT SETUP");
            LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
        }
    }
}
