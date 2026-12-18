package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.common.entities.ally.illager.AbstractIllagerServant;
import com.Polarice3.Goety.common.entities.ally.illager.raider.Prisoner;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Goety (goety_version_range): filter food, ore and shield repair before inventory withdrawal. */
@Mixin({AbstractIllagerServant.ThrowItemGoal.class, Prisoner.ThrowItemGoal.class})
abstract class ShadowServantSupplyMixin {
    // Reject individual candidates, not the result: a shadow must not displace a valid recipient.
    @Redirect(method = "getThrowTarget()Lnet/minecraft/world/entity/LivingEntity;", remap = false,
            at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"),
            require = 1, allow = 1)
    private boolean outlands$acceptRecipient(Predicate<LivingEntity> rule, Object candidate) {
        return candidate instanceof LivingEntity living && rule.test(living) && !MainShadows.isAnyShadow(living);
    }

    // Goety's loot delivery overrides the search and returns the direct owner instead.
    @Mixin(AbstractIllagerServant.ThrowLootGoal.class)
    static abstract class Owner {
        @Inject(method = "getThrowTarget()Lnet/minecraft/world/entity/LivingEntity;", remap = false,
                at = @At("RETURN"), cancellable = true, require = 1, allow = 1)
        private void outlands$checkOwner(CallbackInfoReturnable<LivingEntity> cir) {
            if (MainShadows.isAnyShadow(cir.getReturnValue())) cir.setReturnValue(null);
        }
    }
}
