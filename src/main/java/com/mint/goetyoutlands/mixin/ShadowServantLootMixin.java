package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.common.entities.ally.golem.MudGolem;
import com.Polarice3.Goety.common.entities.ally.illager.AbstractIllagerServant;
import com.Polarice3.Goety.common.entities.ally.illager.raider.Prisoner;
import com.Polarice3.Goety.common.entities.ally.undead.zombie.ZombieVillagerServant;
import com.Polarice3.Goety.common.events.ServantEvents;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Goety (goety_version_range): keep real loot out of projections without cancelling Forge drops. */
@Mixin(ServantEvents.class)
abstract class ShadowServantLootMixin {
    @Shadow(remap = false)
    private static AbstractIllagerServant getIllagerServant(LivingDropsEvent event, LivingEntity victim) {
        throw new AssertionError();
    }

    // Keep Goety's ring filter. Exit this handler before BOTH addDrops and the subsequent clear.
    @Inject(method = "DropEvents(Lnet/minecraftforge/event/entity/living/LivingDropsEvent;)V", remap = false,
            at = @At(value = "INVOKE", target = "Lcom/Polarice3/Goety/common/entities/ally/illager/AbstractIllagerServant;addDrops(Ljava/util/Collection;)V"),
            cancellable = true, require = 1, allow = 1)
    private static void outlands$leaveDrops(LivingDropsEvent event, CallbackInfo ci) {
        if (MainShadows.isAnyShadow(getIllagerServant(event, event.getEntity()))) ci.cancel();
    }

    // Only the trade goods and emeralds in DeathEvent see this zero-slot inventory. Goety drops
    // them at the villager when canAddItem fails; no replacement stacks or extra loot rolls.
    @Unique private static final SimpleContainer outlands$noStorage = new SimpleContainer(0);

    @Redirect(method = "DeathEvent(Lnet/minecraftforge/event/entity/living/LivingDeathEvent;)V", remap = false,
            at = @At(value = "INVOKE", remap = true, target = "Lcom/Polarice3/Goety/common/entities/ally/illager/AbstractIllagerServant;getInventory()Lnet/minecraft/world/SimpleContainer;"),
            require = 4, allow = 4)
    private static SimpleContainer outlands$tradeInventory(AbstractIllagerServant servant) {
        return MainShadows.isAnyShadow(servant) ? outlands$noStorage : servant.getInventory();
    }

    // Goety overrides that can return true independently of Mob.setCanPickUpLoot(false).
    @Mixin({AbstractIllagerServant.class, Prisoner.class, MudGolem.class, ZombieVillagerServant.class})
    static abstract class Pickup {
        @Inject(method = "canPickUpLoot()Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
        private void outlands$noPickup(CallbackInfoReturnable<Boolean> cir) {
            if (MainShadows.isAnyShadow((Entity)(Object)this)) cir.setReturnValue(false);
        }
    }

    // Goety scans for ore even without MiningGoal. Do not remove the projected pickaxe or skip tick().
    @Mixin(Prisoner.class)
    static abstract class Mining {
        @Redirect(method = "tick()V", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"), require = 1, allow = 1)
        private boolean outlands$miningTool(ItemStack stack, TagKey<Item> tag) {
            return stack.is(tag) && (tag != ItemTags.PICKAXES || !MainShadows.isAnyShadow((Entity)(Object)this));
        }
    }
}
