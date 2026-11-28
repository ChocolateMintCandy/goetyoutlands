package com.mint.goetyoutlands.common.magic;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.api.items.magic.IFocus;
import com.Polarice3.Goety.api.magic.ISpell;
import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.common.magic.spells.necromancy.VanguardSpell;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.SEHelper;
import com.Polarice3.Goety.utils.WandUtil;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.common.entity.RunicVanguardServant;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class RunicVanguardSpell extends VanguardSpell {
    public static final ISpell INSTANCE = new RunicVanguardSpell();

    private RunicVanguardSpell() {}

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat stats) {
        if (!(caster instanceof Player) || !ModItems.SPELLWEAVER_STAFF.isPresent()
                || !staff.is(ModItems.SPELLWEAVER_STAFF.get()) || !ModEntities.RUNIC_VANGUARD_SERVANT.isPresent()
                || isShifting(caster)) {
            // Goety's recall already includes both kinds of vanguard, with its usual ownership rules.
            super.SpellResult(level, caster, staff, stats);
            return;
        }

        // Recount at release, using the same predicate and scope as the inherited pre-cast limit check.
        int remaining = summonLimit();
        var countsTowardLimit = summonPredicate();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof LivingEntity living && living.isAlive() && countsTowardLimit.test(living)
                    && entity instanceof IOwned owned && owned.getTrueOwner() == caster) {
                remaining--;
            }
        }
        if (remaining <= 0) return;
        int amount = Math.min(remaining, 2 + level.random.nextInt(3));
        int potency = stats.getPotency();
        int duration = stats.getDuration();
        if (WandUtil.enchantedFocus(caster)) {
            potency += WandUtil.getPotencyLevel(caster);
            duration += WandUtil.getLevels(ModEnchantments.DURATION.get(), caster) + 1;
        }
        for (int i = 0; i < amount; i++) {
            RunicVanguardServant vanguard = ModEntities.RUNIC_VANGUARD_SERVANT.get().create(level);
            if (vanguard == null) return;
            vanguard.setTrueOwner(caster);
            vanguard.moveTo(BlockFinder.SummonRadius(caster.blockPosition(), vanguard, level), 0.0F, 0.0F);
            MobUtil.moveDownToGround(vanguard);
            vanguard.setPersistenceRequired();
            vanguard.setLimitedLife(MobUtil.getSummonLifespan(level) * duration);
            buffSummon(caster, vanguard, potency);
            vanguard.finalizeSpawn(level, level.getCurrentDifficultyAt(caster.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
            SummonSap(caster, vanguard);
            setTarget(caster, vanguard);
            if (level.addFreshEntity(vanguard)) uponSummon(level, caster, staff, vanguard);
            summonAdvancement(caster, vanguard);
        }
        SummonDown(caster);
        playSound(level, caster, ModSounds.VANGUARD_SUMMON.get());
    }

    @Override
    public boolean hasCustomCooldown(LivingEntity caster, ItemStack staff, ItemStack focus, int initialCooldown) {
        // Register against the original focus spell's identity, not this staff-specific replacement.
        if (caster instanceof Player player && focus.getItem() instanceof IFocus holder) {
            ISpell original = holder.getSpell();
            if (original != null && original != this) {
                SEHelper.addSpellCooldown(player, original, initialCooldown);
                return true;
            }
        }
        return false;
    }
}
