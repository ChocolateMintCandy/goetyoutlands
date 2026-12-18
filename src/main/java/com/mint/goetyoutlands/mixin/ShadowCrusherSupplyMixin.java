package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.entities.ally.illager.CrusherServant;
import com.Polarice3.Goety.common.entities.ally.illager.raider.RaiderServant;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Goety (goety_version_range): keep projected equipment out of crusher demand and exchanges. */
@Mixin({CrusherServant.ForgeArmorGoal.class, CrusherServant.ForgeWeaponGoal.class})
abstract class ShadowCrusherSupplyMixin {
    // Both the cache fill and the independent scan at craft time feed recipe selection.
    @Redirect(method = {"getAllies()Ljava/util/List;", "onCraft(Lnet/minecraft/server/level/ServerLevel;)V"}, remap = false,
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
            require = 2, expect = 2, allow = 2)
    private List<RaiderServant> outlands$forgeTargets(Level level, Class<RaiderServant> type, AABB area,
                                                     Predicate<RaiderServant> rule) {
        List<RaiderServant> allies = level.getEntitiesOfClass(type, area, rule);
        allies.removeIf(MainShadows::isAnyShadow);
        return allies;
    }

    // Goety builds these two predicates once per goal and reuses them to prune its cached demand.
    @Mixin({CrusherServant.ForgeOminousSaddleGoal.class, CrusherServant.ForgePuttyGoal.class})
    static abstract class Materials {
        @Inject(method = "predicate(Lcom/Polarice3/Goety/api/entities/IOwned;)Ljava/util/function/Predicate;", remap = false,
                at = @At("RETURN"), cancellable = true, require = 1, allow = 1)
        private static void outlands$materialDemand(IOwned owner, CallbackInfoReturnable<Predicate<LivingEntity>> cir) {
            cir.setReturnValue(cir.getReturnValue().and(Predicate.not(MainShadows::isAnyShadow)));
        }
    }

    // Each Goety goal has one distinct lookup. Filter the fresh list before findFirst, never
    // after Goety has copied the old weapon or consumed the replacement, saddle or putty.
    @Mixin({CrusherServant.EquipArmorGoal.class, CrusherServant.EquipWeaponGoal.class,
            CrusherServant.EquipSaddleGoal.class, CrusherServant.RepairGolemGoal.class})
    static abstract class Delivery {
        @Redirect(method = {"findUnequippedAlly", "findAllyNeedingWeapon", "findUnsaddled", "findGolemNeedingRepairs"},
                remap = false, at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
                require = 1, allow = 1)
        private <T extends LivingEntity> List<T> outlands$deliveryTargets(Level level, Class<T> type, AABB area,
                                                                         Predicate<T> rule) {
            List<T> allies = level.getEntitiesOfClass(type, area, rule);
            allies.removeIf(MainShadows::isAnyShadow);
            return allies;
        }
    }
}
