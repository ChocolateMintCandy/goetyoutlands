package com.mint.goetyoutlands.client.renderer;

import com.mint.goetyoutlands.client.model.TenShadowsArmorModel;
import com.mint.goetyoutlands.client.model.TenShadowsClothMotion;
import com.mint.goetyoutlands.client.model.TenShadowsWheelAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.EnumMap;

@OnlyIn(Dist.CLIENT)
public enum TenShadowsArmorRenderer implements IClientItemExtensions {
    INSTANCE;

    private final EnumMap<EquipmentSlot, HumanoidModel<?>> pieces = new EnumMap<>(EquipmentSlot.class);
    private TenShadowsClothMotion cloth;
    private TenShadowsWheelAnimation wheel;

    public void bake(EntityModelSet models) {
        EnumMap<EquipmentSlot, HumanoidModel<?>> echoes = new EnumMap<>(EquipmentSlot.class);
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            pieces.put(type.getSlot(), new HumanoidModel<>(models.bakeLayer(TenShadowsArmorModel.layer(type))));
            echoes.put(type.getSlot(), new HumanoidModel<>(models.bakeLayer(TenShadowsArmorModel.layer(type))));
        }
        cloth = new TenShadowsClothMotion(pieces.get(EquipmentSlot.CHEST).body);
        wheel = new TenShadowsWheelAnimation(pieces.get(EquipmentSlot.HEAD).head);
        TenShadowsAfterimages.bake(pieces, echoes);
    }

    @Override
    public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        // Forge copies the humanoid anchors next, not their animated children.
        if (slot == EquipmentSlot.HEAD && wheel != null) {
            wheel.pose(wearer, Minecraft.getInstance().getPartialTick());
        } else if (slot == EquipmentSlot.CHEST && cloth != null) {
            cloth.pose(wearer, original, Minecraft.getInstance().getPartialTick());
        }
        return pieces.getOrDefault(slot, original);
    }
}
