package com.mint.goetyoutlands.client.gui;

import com.mint.goetyoutlands.common.data.ShadowRosterData;
import com.mint.goetyoutlands.common.data.ShadowRosterData.Entry;
import com.mint.goetyoutlands.common.data.ShadowRosterData.Page;
import com.mint.goetyoutlands.common.menu.ShadowRosterMenu;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class ShadowRosterScreen extends AbstractContainerScreen<ShadowRosterMenu> {
    private static final ResourceLocation PANEL = texture("shadow_roster_panel_anim");
    private static final ResourceLocation ROW = texture("shadow_roster_row_anim");
    private static final ResourceLocation WIDGETS = texture("shadow_roster_widgets_v3");
    private static final int FRAMES = 8, FRAME_TICKS = 3, ROW_X = 14, ROW_Y = 47, ROW_STEP = 22;
    private static final int ROW_WIDTH = 276, ROW_HEIGHT = 20, NAME_X = 33, STATUS_X = 206;
    private static final int NAME_WIDTH = STATUS_X - NAME_X - 4;
    private static final String KEY = "shadow.goety_outlands.";
    private record Row(boolean selected, String name, String detail) {}
    private Row[] rows;
    private Component capacity, hint, pageNumber;
    private List<FormattedCharSequence> emptyLines;
    private boolean sent;

    public ShadowRosterScreen(ShadowRosterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 196;
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "textures/gui/shadow_roster/" + name + ".png");
    }

    @Override
    protected void init() {
        super.init();
        Page page = menu.page();
        int pages = Page.pages(page.total());
        pageNumber = Component.translatable(KEY + "page", page.index() + 1, pages);
        capacity = Component.translatable(KEY + "selected_count", page.selected().size(), ShadowRosterData.MAX_SELECTED);
        var total = Component.translatable(KEY + "total", page.total());
        if (page.total() > 0) total.append(" · ").append(Component.translatable(KEY + (menu.selectionRefused() ? "selection_full" : "selection_hint")));
        hint = total;
        emptyLines = page.total() == 0 ? font.split(Component.translatable(KEY + "empty"), ROW_WIDTH - 10) : List.of();

        // The server reopens the menu with a new snapshot after each action; lay out its text just once.
        rows = new Row[page.entries().size()];
        for (int i = 0; i < rows.length; i++) {
            final int row = i;
            Entry entry = page.entries().get(i);
            boolean selected = page.selected().contains(entry.id());
            String id = "#" + entry.id().toString().substring(0, 8);
            String detail = entry.customName().isEmpty() ? id
                    : fit(entry.typeName().getString(), NAME_WIDTH - font.width("  " + id)) + "  " + id;
            rows[i] = new Row(selected, fit(entry.displayName().getString(), NAME_WIDTH), detail);
            int y = ROW_Y + i * ROW_STEP + 2;
            button(STATUS_X, y, selected ? Control.SELECTED : Control.STANDBY,
                    Component.translatable(KEY + (selected ? "selected" : "standby")), b -> send(ShadowRosterMenu.SELECT_ROW + row));
            button(264, y, Control.REMOVE, Component.translatable(KEY + "remove"), b -> send(row));
        }
        button(108, 166, Control.PREV, Component.translatable(KEY + "prev"), b -> send(ShadowRosterMenu.PREVIOUS)).active = page.index() > 0;
        button(176, 166, Control.NEXT, Component.translatable(KEY + "next"), b -> send(ShadowRosterMenu.NEXT)).active = page.index() + 1 < pages;
        button(234, 166, Control.DONE, CommonComponents.GUI_DONE, b -> onClose());
    }

    private String fit(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    private Button button(int x, int y, Control control, Component label, Button.OnPress press) {
        return addRenderableWidget(new AtlasButton(leftPos + x, topPos + y, control, label, press));
    }

    private enum Control {
        STANDBY(0, 0, 54, 15, true), SELECTED(0, 48, 54, 15, true), REMOVE(58, 0, 20, 15, false),
        PREV(82, 0, 20, 18, false), NEXT(104, 0, 20, 18, false), DONE(128, 0, 56, 18, true);
        final int u, v, w, h;
        final boolean caption;
        Control(int u, int v, int w, int h, boolean caption) {
            this.u = u; this.v = v; this.w = w; this.h = h; this.caption = caption;
        }
    }

    private final class AtlasButton extends ImageButton {
        private final boolean caption;
        AtlasButton(int x, int y, Control c, Component label, OnPress press) {
            super(x, y, c.w, c.h, c.u, c.v, c.h, WIDGETS, 256, 128, press, label);
            caption = c.caption;
            if (!caption) {
                setTooltip(Tooltip.create(label));
                setTooltipDelay(300);
            }
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            super.renderWidget(g, mouseX, mouseY, partialTick);
            RenderSystem.disableBlend();
            if (caption) renderString(g, font, active ? 0xfff2efff : 0xff746e8f);
        }
    }

    private void send(int button) {
        if (!sent && minecraft != null && minecraft.gameMode != null) {
            sent = true;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        // Use world time so reopening the next page doesn't restart either strip's animation.
        int frame = minecraft.level == null ? 0 : (int)((minecraft.level.getGameTime() / FRAME_TICKS) % FRAMES);
        g.setColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(PANEL, leftPos, topPos, 0, frame * imageHeight, imageWidth, imageHeight, imageWidth, imageHeight * FRAMES);
        for (int i = 0; i < ShadowRosterData.MAX_SELECTED; i++) {
            g.blit(WIDGETS, leftPos + 16 + i * 9, topPos + 29, i < menu.page().selected().size() ? 192 : 202, 14, 7, 7, 256, 128);
        }
        for (int i = 0; i < rows.length; i++) {
            int y = topPos + ROW_Y + i * ROW_STEP;
            boolean selected = rows[i].selected();
            g.blit(ROW, leftPos + ROW_X, y, 0, selected ? (frame + 1) * ROW_HEIGHT : 0, ROW_WIDTH, ROW_HEIGHT, ROW_WIDTH, ROW_HEIGHT * (FRAMES + 1));
            g.blit(WIDGETS, leftPos + 19, y + 5, selected ? 192 : 204, 0, 10, 10, 256, 128);
        }
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        int center = imageWidth / 2;
        g.drawCenteredString(font, title, center, 11, 0xfff0ecff);
        g.drawString(font, capacity, 64, 29, 0xffb8b2d6, false);
        boundedLabel(g, hint, 64 + font.width(capacity) + 6, 288, 29, menu.selectionRefused() ? 0xffffae8f : 0xff8e88a8, true);
        for (int i = 0; i < rows.length; i++) {
            int y = ROW_Y + i * ROW_STEP;
            Row row = rows[i];
            g.drawString(font, row.name(), NAME_X, y + 2, row.selected() ? 0xfff2efff : 0xffa8a2bf);
            g.drawString(font, row.detail(), NAME_X, y + 11, 0xff746e8f, false);
        }
        int y = 101 - emptyLines.size() * font.lineHeight / 2;
        for (var line : emptyLines) {
            g.drawCenteredString(font, line, center, y, 0xffb8b2d6);
            y += font.lineHeight;
        }
        boundedLabel(g, pageNumber, 130, 174, 171, 0xffc6c0de, false);
    }

    // Keep translations and large page numbers inside their gap without dropping the total or covering a button.
    private void boundedLabel(GuiGraphics g, Component text, int left, int right, int y, int color, boolean alignRight) {
        int width = font.width(text), space = right - left;
        if (width <= space) {
            g.drawString(font, text, alignRight ? right - width : (left + right - width) / 2, y, color, false);
        } else if (space > 0) {
            float scale = (float)space / width;
            g.pose().pushPose();
            g.pose().translate(left, y + (1 - scale) * font.lineHeight / 2, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, text, 0, 0, color, false);
            g.pose().popPose();
        }
    }
}
