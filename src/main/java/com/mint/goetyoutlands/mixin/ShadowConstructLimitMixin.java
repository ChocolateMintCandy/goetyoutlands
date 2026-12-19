package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.entities.ally.Leapleaf;
import com.Polarice3.Goety.common.entities.ally.SlimeServant;
import com.Polarice3.Goety.common.entities.ally.Whisperer;
import com.Polarice3.Goety.common.entities.ally.golem.FlameConstruct;
import com.Polarice3.Goety.common.entities.ally.golem.IceGolem;
import com.Polarice3.Goety.common.entities.ally.golem.RedstoneGolem;
import com.Polarice3.Goety.common.entities.ally.undead.GraveGolem;
import com.Polarice3.Goety.common.magic.construct.FlameConstructMold;
import com.Polarice3.Goety.common.magic.construct.GraveGolemMold;
import com.Polarice3.Goety.common.magic.construct.GraveMonstrosityMold;
import com.Polarice3.Goety.common.magic.construct.IceGolemMold;
import com.Polarice3.Goety.common.magic.construct.LeapleafMold;
import com.Polarice3.Goety.common.magic.construct.RedstoneGolemMold;
import com.Polarice3.Goety.common.magic.construct.RedstoneMonstrosityMold;
import com.Polarice3.Goety.common.magic.construct.SpawnFromBlock;
import com.Polarice3.Goety.common.magic.construct.WhispererMold;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Goety (goety_version_range): exclude projections only from player construction limits. */
@Mixin({FlameConstructMold.class, IceGolemMold.class, LeapleafMold.class, WhispererMold.class})
abstract class ShadowConstructLimitMixin {
    @Unique private static final String outlands$check = "conditionsMet(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Z";

    // Each mold has one concrete isAlive call after matching the owner; require one match per target.
    @Group(name = "outlands$mold", min = 1, max = 1)
    @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/golem/FlameConstruct;isAlive()Z"))
    private boolean outlands$countFlame(FlameConstruct servant, Level level, LivingEntity owner) {
        return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
    }

    @Group(name = "outlands$mold", min = 1, max = 1)
    @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/golem/IceGolem;isAlive()Z"))
    private boolean outlands$countIce(IceGolem servant, Level level, LivingEntity owner) {
        return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
    }

    @Group(name = "outlands$mold", min = 1, max = 1)
    @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/Leapleaf;isAlive()Z"))
    private boolean outlands$countLeaf(Leapleaf servant, Level level, LivingEntity owner) {
        return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
    }

    @Group(name = "outlands$mold", min = 1, max = 1)
    @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/Polarice3/Goety/common/entities/ally/Whisperer;isAlive()Z"))
    private boolean outlands$countWhisperer(Whisperer servant, Level level, LivingEntity owner) {
        return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
    }

    // Goety also calls the static golem checks from skull placement, where the placer need not be a player.
    @Mixin({GraveGolemMold.class, RedstoneGolemMold.class, SpawnFromBlock.class})
    static abstract class StaticChecks {
        @Group(name = "outlands$staticMold", min = 1, max = 1)
        @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
                target = "Lcom/Polarice3/Goety/common/entities/ally/undead/GraveGolem;isAlive()Z"))
        private static boolean outlands$countGrave(GraveGolem servant, Level level, LivingEntity owner) {
            return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
        }

        @Group(name = "outlands$staticMold", min = 1, max = 1)
        @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
                target = "Lcom/Polarice3/Goety/common/entities/ally/golem/RedstoneGolem;isAlive()Z"))
        private static boolean outlands$countRedstone(RedstoneGolem servant, Level level, LivingEntity owner) {
            return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
        }

        @Group(name = "outlands$staticMold", min = 1, max = 1)
        @Redirect(method = outlands$check, remap = false, expect = 0, at = @At(value = "INVOKE", remap = true,
                target = "Lcom/Polarice3/Goety/common/entities/ally/SlimeServant;isAlive()Z"))
        private static boolean outlands$countSlime(SlimeServant servant, Level level, LivingEntity owner) {
            return servant.isAlive() && (!(owner instanceof Player) || !MainShadows.isAnyShadow(servant));
        }
    }

    @Mixin({GraveMonstrosityMold.class, RedstoneMonstrosityMold.class})
    static abstract class Monstrosities {
        // After IMonstrosity, the first IOwned reference is INSTANCEOF (then CHECKCAST). Both counters
        // are inside that branch: redirecting isAlive alone would still charge the dimension-wide cap.
        @Redirect(method = outlands$check, remap = false, require = 1, allow = 1,
                at = @At(value = "CONSTANT", args = "classValue=com.Polarice3.Goety.api.entities.IOwned", ordinal = 0))
        private boolean outlands$countMonstrosity(Object candidate, Class<?> type, Level level, LivingEntity owner) {
            return candidate instanceof IOwned && (!(owner instanceof Player)
                    || !(candidate instanceof Entity entity) || !MainShadows.isAnyShadow(entity));
        }
    }
}
