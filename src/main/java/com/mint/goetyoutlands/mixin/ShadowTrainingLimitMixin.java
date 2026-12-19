package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.blocks.entities.BlazingCageBlockEntity;
import com.Polarice3.Goety.common.blocks.entities.GravestoneBlockEntity;
import com.Polarice3.Goety.common.blocks.entities.OssuaryBlockEntity;
import com.Polarice3.Goety.common.blocks.entities.SpiderNestBlockEntity;
import com.Polarice3.Goety.common.entities.ally.spider.SpiderServant;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.AbstractSkeletonServant;
import com.Polarice3.Goety.common.entities.ally.undead.zombie.ZombieServant;
import com.Polarice3.Goety.common.entities.neutral.BlazeServant;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Goety (goety_version_range): filter only the final count test, never the training tick or world query. */
@Mixin({BlazingCageBlockEntity.class, GravestoneBlockEntity.class, OssuaryBlockEntity.class, SpiderNestBlockEntity.class})
abstract class ShadowTrainingLimitMixin {
    // Goety already matched the block's non-null owner. Only shadows need a second owner lookup.
    @Unique
    private static boolean outlands$trainingSlot(LivingEntity servant) {
        return servant.isAlive() && !(MainShadows.isAnyShadow(servant)
                && servant instanceof IOwned owned && owned.getTrueOwner() instanceof Player);
    }

    // Each block invokes isAlive on a different concrete type. Exactly one redirect must match per block.
    @Group(name = "outlands$training", min = 1, max = 1)
    @Redirect(method = "summonLimit()Z", remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/neutral/BlazeServant;isAlive()Z"))
    private boolean outlands$countBlaze(BlazeServant servant) {
        return outlands$trainingSlot(servant);
    }

    @Group(name = "outlands$training", min = 1, max = 1)
    @Redirect(method = "summonLimit()Z", remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/undead/zombie/ZombieServant;isAlive()Z"))
    private boolean outlands$countZombie(ZombieServant servant) {
        return outlands$trainingSlot(servant);
    }

    @Group(name = "outlands$training", min = 1, max = 1)
    @Redirect(method = "summonLimit()Z", remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/undead/skeleton/AbstractSkeletonServant;isAlive()Z"))
    private boolean outlands$countSkeleton(AbstractSkeletonServant servant) {
        return outlands$trainingSlot(servant);
    }

    @Group(name = "outlands$training", min = 1, max = 1)
    @Redirect(method = "summonLimit()Z", remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/spider/SpiderServant;isAlive()Z"))
    private boolean outlands$countSpider(SpiderServant servant) {
        return outlands$trainingSlot(servant);
    }
}
