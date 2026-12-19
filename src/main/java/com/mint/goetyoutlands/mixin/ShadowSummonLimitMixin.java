package com.mint.goetyoutlands.mixin;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.common.ritual.RitualRequirements;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mint.goetyoutlands.goety_outlands;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Goety (goety_version_range): filter real summon counts and Outlands necromancer inputs only. */
@Mixin(RitualRequirements.class)
abstract class ShadowSummonLimitMixin {
    // The altar calls this lookup directly, before the ritual can check its candidate. Keep Goety's first-match order.
    @Redirect(method = "getConvertEntity(Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Mob;",
            remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"),
            require = 1, allow = 1)
    private static List<Mob> outlands$conversionCandidates(Level level, Class<Mob> type, AABB area,
                                                           TagKey<EntityType<?>> tag, BlockPos pos, Level world) {
        ResourceLocation id = tag.location();
        if (goety_outlands.MOD_ID.equals(id.getNamespace()) && ("illager_necromancer_convertible".equals(id.getPath())
                || "archmage_necromancer_convertible".equals(id.getPath()))) {
            return level.getEntitiesOfClass(type, area, mob -> !mob.isSpectator() && mob.isAlive() && !MainShadows.isAnyShadow(mob));
        }
        return level.getEntitiesOfClass(type, area);
    }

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
