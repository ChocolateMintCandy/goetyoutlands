package com.mint.goetyoutlands.common.menu;

import com.mint.goetyoutlands.Register.ShadowMenus;
import com.mint.goetyoutlands.common.data.ShadowRosterData;
import com.mint.goetyoutlands.common.data.ShadowRosterData.Entry;
import com.mint.goetyoutlands.common.data.ShadowRosterData.Page;
import com.mint.goetyoutlands.common.shadow.ShadowBinding;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkHooks;

public final class ShadowRosterMenu extends AbstractContainerMenu {
    public static final int PREVIOUS = ShadowRosterData.PAGE_SIZE, NEXT = PREVIOUS + 1, SELECT_ROW = NEXT + 1;
    private final Page page;
    private final boolean selectionRefused;

    private ShadowRosterMenu(int id, Page page, boolean selectionRefused) {
        super(ShadowMenus.ROSTER.get(), id);
        this.page = page;
        this.selectionRefused = selectionRefused;
    }

    public Page page() { return page; }
    public boolean selectionRefused() { return selectionRefused; }

    public static void open(ServerPlayer player, int requestedPage) {
        open(player, requestedPage, false);
    }

    private static void open(ServerPlayer player, int requestedPage, boolean selectionRefused) {
        Page snapshot = ShadowRosterData.get(player.serverLevel()).page(player.getUUID(), requestedPage);
        NetworkHooks.openScreen(player, new SimpleMenuProvider((id, inv, who) -> new ShadowRosterMenu(id, snapshot, selectionRefused),
                Component.translatable("shadow.goety_outlands.roster")), buf -> {
            buf.writeVarInt(snapshot.index());
            buf.writeVarInt(snapshot.total());
            for (Entry entry : snapshot.entries()) {
                buf.writeUUID(entry.id());
                buf.writeResourceLocation(entry.type());
                buf.writeUtf(entry.customName(), ShadowRosterData.NAME_LIMIT);
            }
            buf.writeVarInt(snapshot.selected().size());
            for (UUID id : snapshot.selected()) buf.writeUUID(id);
            buf.writeBoolean(selectionRefused);
        });
    }

    public static ShadowRosterMenu fromNetwork(int id, Inventory inventory, FriendlyByteBuf buf) {
        int index = buf.readVarInt(), total = buf.readVarInt();
        if (total < 0 || index < 0 || index >= Page.pages(total)) throw new IllegalArgumentException("Invalid shadow roster page");
        int size = Math.min(ShadowRosterData.PAGE_SIZE, total - index * ShadowRosterData.PAGE_SIZE);
        var entries = new ArrayList<Entry>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(buf.readUUID(), buf.readResourceLocation(), buf.readUtf(ShadowRosterData.NAME_LIMIT)));
        }
        int count = buf.readVarInt();
        if (count < 0 || count > Math.min(total, ShadowRosterData.MAX_SELECTED)) throw new IllegalArgumentException("Invalid shadow selection count");
        Set<UUID> selected = new HashSet<>();
        for (int i = 0; i < count; i++) {
            if (!selected.add(buf.readUUID())) throw new IllegalArgumentException("Duplicate shadow selection");
        }
        return new ShadowRosterMenu(id, new Page(index, total, entries, selected), buf.readBoolean());
    }

    @Override
    public boolean clickMenuButton(Player sender, int button) {
        if (!(sender instanceof ServerPlayer player) || player.containerMenu != this || !stillValid(player)) return false;
        int index = page.index();
        boolean refused = false;
        if (button == PREVIOUS && index > 0) index--;
        else if (button == NEXT && index + 1 < Page.pages(page.total())) index++;
        else if (button >= SELECT_ROW && button < SELECT_ROW + page.entries().size()) {
            UUID id = page.entries().get(button - SELECT_ROW).id();
            boolean select = !page.selected().contains(id);
            refused = ShadowRosterData.get(player.serverLevel()).setSelected(player.getUUID(), id, select)
                    == ShadowRosterData.SelectionResult.FULL;
        } else if (button >= 0 && button < page.entries().size()) {
            // Resolve the row on the server's original page, not by its index in a changing roster.
            Entry entry = page.entries().get(button);
            if (ShadowRosterData.get(player.serverLevel()).remove(player.getUUID(), entry.id())) {
                player.displayClientMessage(Component.translatable("shadow.goety_outlands.removed", entry.displayName()), true);
            }
        } else return false;
        open(player, index, refused);
        return true;
    }

    @Override public boolean stillValid(Player player) { return ShadowBinding.available(player); }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
