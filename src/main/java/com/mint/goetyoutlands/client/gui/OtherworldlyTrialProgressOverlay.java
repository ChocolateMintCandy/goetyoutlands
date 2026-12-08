package com.mint.goetyoutlands.client.gui;

import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.mint.goetyoutlands.compat.ars.OtherworldlyTrialRitual;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class OtherworldlyTrialProgressOverlay {
    @SubscribeEvent public static void register(RegisterGuiOverlaysEvent event) {
        if (goety_outlands.hasArsNouveau()) {
            event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "otherworldly_trial", ArsHud::render);
        }
    }

    private static final class ArsHud {
        private static final int WIDTH = 96;
        private static final Component LABEL = Component.translatable("gui.goety_outlands.otherworldly_trial.progress");

        static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.hideGui || mc.screen != null || mc.level == null || mc.player == null || mc.player.isSpectator()) return;
            if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                    || !(mc.level.getBlockEntity(hit.getBlockPos()) instanceof RitualBrazierTile brazier)
                    || !(brazier.ritual instanceof OtherworldlyTrialRitual trial) || !trial.getContext().isStarted) return;

            int x = (width - WIDTH) / 2, y = height / 2 - 30;
            int fill = Mth.clamp(trial.getProgress(), 0, OtherworldlyTrialRitual.DURATION_TICKS) * WIDTH / OtherworldlyTrialRitual.DURATION_TICKS;
            graphics.drawCenteredString(mc.font, LABEL, width / 2, y - 10, 0xFFFFFF);
            graphics.fill(x - 1, y - 1, x + WIDTH + 1, y + 5, 0xFF34263F);
            graphics.fill(x, y, x + WIDTH, y + 4, 0xFF211A2A);
            graphics.fill(x, y, x + fill, y + 4, 0xFFD594F3);
        }
    }

    private OtherworldlyTrialProgressOverlay() { }
}
