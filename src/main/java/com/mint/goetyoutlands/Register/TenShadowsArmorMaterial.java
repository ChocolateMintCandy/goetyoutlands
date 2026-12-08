package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.crafting.Ingredient;

enum TenShadowsArmorMaterial implements ArmorMaterial {
    INSTANCE;

    private static final ArmorMaterial BASE = ArmorMaterials.NETHERITE;

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> 777;
            case CHESTPLATE -> 1872;
            case LEGGINGS -> 1278;
            case BOOTS -> 999;
        };
    }

    @Override public int getDefenseForType(ArmorItem.Type type) { return BASE.getDefenseForType(type); }
    @Override public int getEnchantmentValue() { return BASE.getEnchantmentValue(); }
    @Override public float getToughness() { return BASE.getToughness(); }
    @Override public float getKnockbackResistance() { return BASE.getKnockbackResistance(); }
    @Override public SoundEvent getEquipSound() { return BASE.getEquipSound(); }
    @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }

    @Override public String getName() { return goety_outlands.MOD_ID + ":ten_shadows_armor"; }
}
