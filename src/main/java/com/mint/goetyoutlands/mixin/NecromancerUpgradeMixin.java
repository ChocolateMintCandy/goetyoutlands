package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.common.entities.neutral.AbstractNecromancer;
import com.mint.goetyoutlands.Config;
import com.mint.goetyoutlands.Register.ModEntities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

/** Goety (goety_version_range): change the soul-jar heal only, leaving bone healing and item use to Goety. */
@Mixin(AbstractNecromancer.class)
abstract class NecromancerUpgradeMixin {
    @ModifyArg(method = "mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            slice = @Slice(from = @At(value = "INVOKE", remap = false,
                    target = "Lcom/Polarice3/Goety/common/entities/neutral/AbstractNecromancer;setNecroLevel(I)V")),
            at = @At(value = "INVOKE", target = "Lcom/Polarice3/Goety/common/entities/neutral/AbstractNecromancer;heal(F)V"),
            index = 0, require = 1, allow = 1)
    private float outlands$jarHealing(float original) {
        EntityType<?> type = ((Entity)(Object)this).getType();
        if (type == ModEntities.ILLAGER_NECROMANCER_SERVANT.get()) return Config.ILLAGER_NECROMANCER.baseHealth.get().floatValue();
        if (ModEntities.ARCHMAGE_NECROMANCER_SERVANT.isPresent() && type == ModEntities.ARCHMAGE_NECROMANCER_SERVANT.get()) {
            return Config.ARCHMAGE_NECROMANCER.baseHealth.get().floatValue();
        }
        return original;
    }
}
