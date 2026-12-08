package com.mint.goetyoutlands.client.gui;

import com.mint.goetyoutlands.common.entity.OutlandsChimera;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class OutlandsChimeraBossBar {
    private static final int WIDTH = 182, HEIGHT = 8, FRAME_WIDTH = 200, FRAME_HEIGHT = 16;
    private static final int STRIP_WIDTH = 364, FLASH_TICKS = 8, MAX_TRACKED = 256;
    private static final ResourceLocation FRAME = texture("frame"), FILL = texture("fill"), HURT = texture("hurt");
    private static final Map<UUID, Gauge> gauges = new HashMap<>();

    private OutlandsChimeraBossBar() {}

    private static ResourceLocation texture(String part) {
        return ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "textures/gui/boss_bar/outlands_chimera_boss_bar_" + part + ".png");
    }

    private static int pixels(float fraction) {
        return Mth.ceil(WIDTH * Mth.clamp(fraction, 0f, 1f));
    }

    private static final class Gauge {
        final int entityId;
        float lastHealth = Float.NaN;
        int hurtWidth;
        long flashUntil;

        Gauge(int entityId) { this.entityId = entityId; }

        void observe(OutlandsChimera boss) {
            float hp = boss.getHealth();
            if (hp == lastHealth) return;
            // BossEvent progress lerps over several render frames; those frames are not separate hits.
            if (hp < lastHealth) {
                hurtWidth = pixels(hp / boss.getMaxHealth());
                flashUntil = boss.level().getGameTime() + FLASH_TICKS;
            } else {
                flashUntil = 0; // First sight of an already wounded boss or a heal isn't a hit.
            }
            lastHealth = hp;
        }
    }

    private static Gauge track(OutlandsChimera boss) {
        UUID id = boss.getUUID();
        Gauge gauge = gauges.get(id);
        if (gauge == null || gauge.entityId != boss.getId()) {
            if (gauge == null && gauges.size() >= MAX_TRACKED) return null;
            gauge = new Gauge(boss.getId());
            gauges.put(id, gauge);
        }
        return gauge;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof OutlandsChimera boss) track(boss);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof OutlandsChimera boss && boss.level().isClientSide()) {
            Gauge gauge = track(boss);
            if (gauge != null) gauge.observe(boss);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof OutlandsChimera boss) {
            Gauge gauge = gauges.get(boss.getUUID());
            if (gauge != null && gauge.entityId == boss.getId()) gauges.remove(boss.getUUID());
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) gauges.clear();
    }

    @SubscribeEvent
    public static void draw(CustomizeGuiOverlayEvent.BossEventProgress event) {
        var bar = event.getBossEvent();
        Gauge gauge = gauges.get(bar.getId());
        var mc = Minecraft.getInstance();
        if (gauge == null || mc.level == null) return;

        event.setCanceled(true);
        event.setIncrement(Math.max(event.getIncrement(), FRAME_HEIGHT + mc.font.lineHeight + 2));
        GuiGraphics gui = event.getGuiGraphics();
        int x = event.getX(), top = event.getY(), y = top + (FRAME_HEIGHT - HEIGHT) / 2;
        long now = mc.level.getGameTime();
        gui.fill(x, y, x + WIDTH, y + HEIGHT, 0xFF1A1324);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (now < gauge.flashUntil) {
            // Use the synced health edge: the bar's interpolated progress can still include lost HP.
            int age = (int)(now + FLASH_TICKS - gauge.flashUntil);
            if (gauge.hurtWidth > 0) gui.blit(HURT, x, y, age * 6, age, gauge.hurtWidth, HEIGHT, 256, 16);
        } else {
            int filled = pixels(bar.getProgress());
            int u = Math.floorMod(now, STRIP_WIDTH), first = Math.min(filled, STRIP_WIDTH - u);
            if (first > 0) gui.blit(FILL, x, y, u, 0, first, HEIGHT, STRIP_WIDTH, HEIGHT);
            if (first < filled) gui.blit(FILL, x + first, y, 0, 0, filled - first, HEIGHT, STRIP_WIDTH, HEIGHT);
        }
        gui.blit(FRAME, x - (FRAME_WIDTH - WIDTH) / 2, top, 0, 0, FRAME_WIDTH, FRAME_HEIGHT, FRAME_WIDTH, FRAME_HEIGHT);
        gui.drawCenteredString(mc.font, bar.getName(), x + WIDTH / 2, top - mc.font.lineHeight, 0xFFFFFF);
    }
}
