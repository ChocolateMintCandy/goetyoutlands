package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.common.ritual.RitualRequirements;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Goety (goety_version_range): filter only the counts, not ownership, recall or servant AI. */
@Mixin(RitualRequirements.class)
abstract class ShadowSummonLimitMixin {
    @Redirect(method = "canSummon(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/EntityType;)Z",
            remap = false, at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"),
            require = 1, allow = 1)
    private static boolean outlands$ritualSlot(Predicate<Entity> rule, Object candidate, Level level, Player player,
                                                EntityType<?> requested) {
        if (!(candidate instanceof Entity entity) || !rule.test(entity) || MainShadows.isAnyShadow(entity)) return false;
        // Only Goety's three ordinary variants share the overly broad AbstractNecromancer predicate.
        if (requested != ModEntityType.NECROMANCER_SERVANT.get() && requested != ModEntityType.CAIRN_NECROMANCER_SERVANT.get()
                && requested != ModEntityType.MOSSY_NECROMANCER_SERVANT.get()) return true;
        EntityType<?> type = entity.getType();
        return type != ModEntities.ILLAGER_NECROMANCER_SERVANT.get()
                && (!ModEntities.ARCHMAGE_NECROMANCER_SERVANT.isPresent() || type != ModEntities.ARCHMAGE_NECROMANCER_SERVANT.get());
    }

    // Goety's non-player casters still count their own troops, including shadow descendants.
    @Mixin(SummonSpell.class)
    static abstract class Focus {
        @Redirect(method = "conditionsMet(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)Z",
                remap = false, at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"),
                require = 1, allow = 1)
        private boolean outlands$focusSlot(Predicate<LivingEntity> rule, Object candidate, ServerLevel level, LivingEntity caster) {
            return candidate instanceof LivingEntity living && rule.test(living)
                    && (!(caster instanceof Player) || !MainShadows.isAnyShadow(living));
        }
    }
}
