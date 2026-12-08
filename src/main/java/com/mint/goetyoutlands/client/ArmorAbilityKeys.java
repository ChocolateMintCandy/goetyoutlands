package com.mint.goetyoutlands.client;

import com.mint.goetyoutlands.api.client.ArmorAbilityKeyEvent;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class ArmorAbilityKeys {
    private static final KeyMapping ABILITY = new KeyMapping("key.goety_outlands.armor_ability", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.goety_outlands");

    private ArmorAbilityKeys() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        while (ABILITY.consumeClick()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null || mc.getOverlay() != null) continue;
            boolean sneaking = mc.options.keyShift.isDown() || mc.player.isShiftKeyDown();
            MinecraftForge.EVENT_BUS.post(new ArmorAbilityKeyEvent(mc.player, sneaking));
        }
    }

    @Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(ABILITY); }
    }
}
