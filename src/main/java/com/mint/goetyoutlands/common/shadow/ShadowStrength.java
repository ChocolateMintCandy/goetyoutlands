package com.mint.goetyoutlands.common.shadow;

import java.util.UUID;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jetbrains.annotations.Nullable;

final class ShadowStrength {
    static final float FRACTION = .5F;
    private static final UUID HEALTH = UUID.fromString("5bf10211-6d45-48d6-96a5-564816e199bf");
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private ShadowStrength() {}

    static boolean isReduced(@Nullable LivingEntity fighter) {
        return fighter != null && MainShadows.isAnyShadow(fighter);
    }

    static void prepareChild(LivingEntity child, boolean newborn) {
        var hp = child.getAttribute(Attributes.MAX_HEALTH);
        if (hp == null || hp.getModifier(HEALTH) != null) return;
        float previous = child.getHealth();
        // Relative to this child's own native attributes, never multiplied by its parent's modifier.
        hp.addPermanentModifier(new AttributeModifier(HEALTH, "Shadow vitality", FRACTION - 1,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
        child.setHealth(Math.min(child.getMaxHealth(), newborn ? previous * FRACTION : previous));
    }

    static boolean prepareMain(LivingEntity fighter, float sourceMax) {
        var hp = fighter.getAttribute(Attributes.MAX_HEALTH);
        if (hp == null || !(sourceMax > 0) || !Float.isFinite(sourceMax)) return false;
        if (hp.getModifier(HEALTH) != null) return true;
        // The newborn hasn't ticked its equipment yet. Account for its HP gear before computing the ratio;
        // vanilla later replaces these same modifier UUIDs, rather than applying the equipment twice.
        for (EquipmentSlot slot : SLOTS) {
            for (var mod : fighter.getItemBySlot(slot).getAttributeModifiers(slot).get(Attributes.MAX_HEALTH)) {
                hp.removeModifier(mod.getId());
                hp.addTransientModifier(mod);
            }
        }
        double nativeMax = hp.getValue();
        if (!(nativeMax > 0) || !Double.isFinite(nativeMax)) return false;
        hp.addTransientModifier(new AttributeModifier(HEALTH, "Shadow vitality", sourceMax * FRACTION / nativeMax - 1,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
        fighter.setHealth(fighter.getMaxHealth()); // Once on admission, never as a per-tick heal.
        return true;
    }
}
