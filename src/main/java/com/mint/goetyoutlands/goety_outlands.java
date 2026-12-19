package com.mint.goetyoutlands;

import com.Polarice3.Goety.common.ritual.ModRitualFactory;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.Register.ModParticles;
import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.Register.ShadowMenus;
import com.mint.goetyoutlands.Register.TenShadowsMotionSync;
import com.mint.goetyoutlands.Register.TenShadowsWheelSync;
import com.mint.goetyoutlands.Register.goety_outlandsTab;
import com.mint.goetyoutlands.common.ritual.NecromancerConversionRitual;
import com.mint.goetyoutlands.compat.ars.ArchmageArsCombat;
import com.mint.goetyoutlands.compat.ars.GoetySchoolGlyphs;
import com.mint.goetyoutlands.compat.ars.OtherworldlyTrialRitual;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;

@Mod(goety_outlands.MOD_ID)
public class goety_outlands
{
    public static final String MOD_ID = "goety_outlands";

    public goety_outlands(FMLJavaModLoadingContext context)
    {
        IEventBus modEventBus = context.getModEventBus();

        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        // Bind by name: Goety's custom registry need not exist during mod construction.
        DeferredRegister<ModRitualFactory> rituals = DeferredRegister.create(new ResourceLocation("goety", "ritual_factory"), MOD_ID);
        rituals.register("convert_necromancer", () -> new ModRitualFactory(NecromancerConversionRitual::new));
        rituals.register(modEventBus);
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

        modEventBus.addListener(this::commonSetup);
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
    }
}
