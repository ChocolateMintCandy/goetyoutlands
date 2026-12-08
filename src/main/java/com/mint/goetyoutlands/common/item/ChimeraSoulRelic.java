package com.mint.goetyoutlands.common.item;

import com.Polarice3.Goety.api.entities.IOwned;
import com.hollingsworth.arsnouveau.setup.registry.ModEntities;
import com.mint.goetyoutlands.common.data.ChimeraSoulData;
import com.mint.goetyoutlands.common.data.WildenHuntData;
import com.mint.goetyoutlands.common.entity.WildenChimeraServant;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

import static com.mint.goetyoutlands.Register.ModEntities.*;

public final class ChimeraSoulRelic extends Item {
    public ChimeraSoulRelic() { super(new Properties().rarity(Rarity.UNCOMMON).stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> text, TooltipFlag flags) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return;
        if (tag.contains(ChimeraSoulData.OWNER_NAME, Tag.TAG_STRING)) {
            text.add(Component.translatable(getDescriptionId() + ".owner", tag.getString(ChimeraSoulData.OWNER_NAME)).withStyle(ChatFormatting.GRAY));
        }
        if (tag.contains("Name")) {
            Component name = Component.Serializer.fromJson(tag.getString("Name"));
            if (name != null) text.add(Component.translatable(getDescriptionId() + ".bound", name));
        }
    }

    public static int remainingDisplayTicks(ItemStack stack, @Nullable Level level) {
        CompoundTag tag = stack.getTag();
        if (tag == null || level == null) return 0;
        long remaining = tag.getLong(ChimeraSoulData.REVIVE_AT) - level.getGameTime();
        return (int) Math.max(0L, Math.min(ChimeraSoulData.REVIVAL_DELAY_TICKS, remaining));
    }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(holder instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.hasUUID("Seal") && (!tag.contains(ChimeraSoulData.OWNER_NAME, Tag.TAG_STRING)
                || !tag.contains(ChimeraSoulData.REVIVE_AT, Tag.TAG_LONG))) {
            ChimeraSoulData.get(player.serverLevel()).restoreSealDisplay(player, stack);
        }
    }

    private static boolean eligible(LivingEntity target, UUID owner, WildenHuntData roster, UUID boundChimera) {
        var type = target.getType();
        if (type == ModEntities.WILDEN_HUNTER.get() || type == ModEntities.WILDEN_STALKER.get()
                || type == ModEntities.WILDEN_GUARDIAN.get()) return true;
        if (type != WILDEN_HUNTER_SERVANT.get() && type != WILDEN_STALKER_SERVANT.get() && type != WILDEN_GUARDIAN_SERVANT.get()) return false;
        UUID parent = ((IOwned) target).getOwnerId();
        // The seal also proves ownership of the fallen chimera, no longer in the live roster.
        return parent != null && (owner.equals(parent) || boundChimera.equals(parent) || roster.ownsChimera(owner, parent));
    }

    public static boolean revive(ServerPlayer player, LivingEntity target, ItemStack seal) {
        ServerLevel level = player.serverLevel();
        if (!target.isAlive() || target.level() != level || player.isSpectator()) return false;
        UUID owner = player.getUUID();
        ChimeraSoulData ledger = ChimeraSoulData.get(level);
        CompoundTag soul = ledger.findReadyToRevive(player, seal);
        if (soul == null) return false;
        UUID id = soul.getUUID("Chimera");
        WildenHuntData roster = WildenHuntData.get(level);
        if (roster.chimeraSlots(owner) == 0 || !eligible(target, owner, roster, id)) return false;

        WildenChimeraServant revived = WILDEN_CHIMERA_SERVANT.get().create(level);
        if (revived == null) return false;
        revived.setUUID(id);
        revived.moveTo(target.getX(), target.getY(), target.getZ(), target.getYRot(), 0);
        var box = revived.getBoundingBox();
        if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(target, box)) return false;
        // Only retire the original corpse, never a living duplicate.
        for (ServerLevel dimension : level.getServer().getAllLevels()) {
            Entity previous = dimension.getEntity(id);
            if (previous == null) continue;
            if (!(previous instanceof WildenChimeraServant corpse) || !corpse.isDeadOrDying()) return false;
            corpse.remove(Entity.RemovalReason.KILLED);
        }
        revived.readSoulTraits(soul);
        if (soul.contains("Name")) revived.setCustomName(Component.Serializer.fromJson(soul.getString("Name")));
        revived.setTrueOwner(player);
        revived.setPersistenceRequired();
        revived.setHealth(revived.getMaxHealth());
        if (!level.addFreshEntity(revived)) return false;
        ledger.redeemed(id);
        target.discard();
        MainShadows.forgetOriginal(level, target.getUUID());
        seal.shrink(1);
        revived.spawnAnim();
        return true;
    }
}
