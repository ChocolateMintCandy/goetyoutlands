package com.mint.goetyoutlands.common.entity;

import com.Polarice3.Goety.common.entities.ally.undead.skeleton.NecromancerServant;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.items.revive.SoulJar;
import com.Polarice3.Goety.config.ItemConfig;
import com.Polarice3.Goety.config.MobsConfig;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.SEHelper;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class NecromancerSoulJars {
    private NecromancerSoulJars() { }

    static void seal(NecromancerServant servant, String expectedType) {
        if (!(servant.level() instanceof ServerLevel) || !servant.isAddedToWorld() || servant.isRemoved()
                || MainShadows.isAnyShadow(servant) || !MobsConfig.NecromancerSoulJar.get()
                || !(servant.getTrueOwner() instanceof Player owner) || owner.isRemoved()) return;

        Inventory inventory = owner.getInventory();
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            ItemStack empty = inventory.items.get(slot);
            if (!empty.is(ModItems.EMPTY_SOUL_JAR.get())) continue;
            ItemStack filled = new ItemStack(ModItems.SOUL_JAR.get());
            try {
                SoulJar.setOwnerName(owner, filled);
                SoulJar.setSummon(servant, filled);
            } catch (RuntimeException ex) {
                LogUtils.getLogger().warn("Could not save necromancer {} to soul jar", servant.getUUID(), ex);
                return;
            }
            // Goety writes the type before Entity.save, which can fail without throwing.
            CompoundTag saved = filled.getTagElement("entity");
            if (saved == null || !expectedType.equals(saved.getString("entity")) || !expectedType.equals(saved.getString("id"))
                    || !saved.hasUUID("UUID") || !servant.getUUID().equals(saved.getUUID("UUID"))
                    || !saved.hasUUID("Owner") || !owner.getUUID().equals(saved.getUUID("Owner"))) {
                LogUtils.getLogger().warn("Incomplete soul jar for necromancer {} owned by {}", servant.getUUID(), owner.getUUID());
                return;
            }

            // Dismount callbacks during serialization may have changed the original slot.
            if (inventory.items.get(slot) != empty || !empty.is(ModItems.EMPTY_SOUL_JAR.get())) return;
            boolean consume = !owner.isCreative();
            if (consume) empty.shrink(1);
            if (deliver(owner, inventory, filled)) {
                SEHelper.addSpecificCooldown(owner, filled, MathHelper.secondsToTicks(ItemConfig.ReviveSecondsCool.get()));
            } else if (consume) {
                empty.grow(1);
            }
            return;
        }
    }

    private static boolean deliver(Player owner, Inventory inventory, ItemStack filled) {
        // A full creative inventory can report success while discarding the item. Keep the cooldown key intact, too.
        if (inventory.getFreeSlot() >= 0 && inventory.add(filled.copy())) return true;
        ItemEntity drop = owner.drop(filled, false, true);
        return drop != null && !drop.isRemoved() && (drop.isAddedToWorld()
                || (owner.captureDrops() != null && owner.captureDrops().contains(drop)));
    }
}
