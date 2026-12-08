package com.mint.goetyoutlands.common.item;

import com.Polarice3.Goety.api.items.armor.ISoulDiscount;
import com.mint.goetyoutlands.client.renderer.TenShadowsArmorRenderer;
import com.mint.goetyoutlands.common.data.ShadowRosterData;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

public final class TenShadowsArmorItem extends ArmorItem implements ISoulDiscount {
    private static final int SOUL_DISCOUNT_PERCENT = 5;
    public static final int DAMAGE_REDUCTION_PERCENT = 5;
    private static final String TOOLTIP = "item.goety_outlands.ten_shadows_armor.";
    private static final String TEXTURE = goety_outlands.MOD_ID + ":textures/models/armor/ten_shadows_armor.png";

    public TenShadowsArmorItem(ArmorMaterial material, Type type, Properties properties) {
        super(material, type, properties);
    }

    @Override
    public int getSoulDiscount(EquipmentSlot slot, ItemStack stack) {
        return slot == getEquipmentSlot() ? SOUL_DISCOUNT_PERCENT : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(soulDiscountTooltip(stack));
        tooltip.add(Component.translatable(TOOLTIP + "damage_reduction", DAMAGE_REDUCTION_PERCENT).withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable(TOOLTIP + "set").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable(TOOLTIP + "set.desc", ShadowRosterData.MAX_SELECTED).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity wearer, EquipmentSlot slot, @Nullable String overlay) {
        return TEXTURE;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(TenShadowsArmorRenderer.INSTANCE);
    }
}
