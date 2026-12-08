package com.mint.goetyoutlands.client;

import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.common.data.ChimeraSoulData;
import com.mint.goetyoutlands.common.item.ChimeraSoulRelic;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ChimeraSoulSealOverlay {
    @SubscribeEvent public static void register(RegisterItemDecorationsEvent event) {
        if (!ModItems.CHIMERA_SOUL_RELIC.isPresent()) return;
        event.register(ModItems.CHIMERA_SOUL_RELIC.get(), (graphics, font, stack, x, y) -> {
            int ticks = ChimeraSoulRelic.remainingDisplayTicks(stack, Minecraft.getInstance().level);
            if (ticks > 0) {
                int duration = ChimeraSoulData.REVIVAL_DELAY_TICKS;
                int height = (16 * ticks + duration - 1) / duration;
                graphics.fill(RenderType.guiOverlay(), x, y + 16 - height, x + 16, y + 16, 0x7FFFFFFF);
            }
            return false;
        });
    }

    private ChimeraSoulSealOverlay() { }
}
