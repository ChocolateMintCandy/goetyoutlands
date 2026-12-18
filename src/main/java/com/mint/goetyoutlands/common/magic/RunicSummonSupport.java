package com.mint.goetyoutlands.common.magic;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import com.Polarice3.Goety.common.entities.ally.Summoned;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.WandUtil;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class RunicSummonSupport {
    private RunicSummonSupport() {}

    // Recheck at release: the number of loaded, directly owned servants can change during the cast.
    private static int remainingSlots(SummonSpell spell, ServerLevel level, LivingEntity caster) {
        int remaining = spell.summonLimit();
        if (remaining <= 0) return 0;
        var countsTowardLimit = spell.summonPredicate();
        boolean playerCast = caster instanceof Player;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof LivingEntity living && entity instanceof IOwned owned
                    && living.isAlive() && countsTowardLimit.test(living) && owned.getTrueOwner() == caster
                    && (!playerCast || !MainShadows.isAnyShadow(living))) {
                if (--remaining == 0) return 0;
            }
        }
        return remaining;
    }

    static void summon(SummonSpell spell, ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat stats,
                       EntityType<? extends Summoned> type, int minCount, int maxCount) {
        int remaining = remainingSlots(spell, level, caster);
        if (remaining == 0) return;
        int amount = Math.min(remaining, minCount + level.random.nextInt(maxCount - minCount + 1));
        int potency = stats.getPotency();
        int duration = stats.getDuration();
        if (WandUtil.enchantedFocus(caster)) {
            potency += WandUtil.getPotencyLevel(caster);
            duration += WandUtil.getLevels(ModEnchantments.DURATION.get(), caster) + 1;
        }

        boolean spawned = false;
        for (int i = 0; i < amount; i++) {
            Summoned servant = type.create(level);
            if (servant == null) continue;
            servant.setTrueOwner(caster);
            servant.moveTo(BlockFinder.SummonRadius(caster.blockPosition(), servant, level), 0.0F, 0.0F);
            MobUtil.moveDownToGround(servant);
            servant.setPersistenceRequired();
            servant.setLimitedLife(MobUtil.getSummonLifespan(level) * duration);
            spell.buffSummon(caster, servant, potency);
            servant.finalizeSpawn(level, level.getCurrentDifficultyAt(caster.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
            spell.SummonSap(caster, servant);
            spell.setTarget(caster, servant);
            if (!level.addFreshEntity(servant)) continue;
            spawned = true;
            spell.uponSummon(level, caster, staff, servant);
            spell.summonAdvancement(caster, servant);
        }
        if (spawned) {
            spell.SummonDown(caster);
            spell.playSound(level, caster, ModSounds.VANGUARD_SUMMON.get());
        }
    }
}
