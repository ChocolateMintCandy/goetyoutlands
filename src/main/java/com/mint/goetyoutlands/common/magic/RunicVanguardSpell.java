package com.mint.goetyoutlands.common.magic;

import com.Polarice3.Goety.api.items.magic.IFocus;
import com.Polarice3.Goety.api.magic.ISpell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.common.magic.spells.necromancy.VanguardSpell;
import com.Polarice3.Goety.utils.SEHelper;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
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

        RunicSummonSupport.summon(this, level, caster, staff, stats, ModEntities.RUNIC_VANGUARD_SERVANT.get(), 2, 4);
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
