package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import com.hollingsworth.arsnouveau.api.spell.SpellCaster;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class InscribedFocusSpell extends Spell {
    // Goety normally charges before SpellResult. Let Ars' successful-cast callback settle the actual price instead.
    @Override public int defaultSoulCost() { return 0; }
    @Override public int soulCost(LivingEntity caster, ItemStack staff) { return 0; }
    @Override public int defaultCastDuration() { return 0; }
    @Override public int defaultSpellCooldown() { return 0; }

    @Override
    public boolean conditionsMet(ServerLevel level, LivingEntity caster) {
        return caster instanceof Player && !pendingPriceUpdate(caster.getMainHandItem()) && !pendingPriceUpdate(caster.getOffhandItem());
    }

    private static boolean pendingPriceUpdate(ItemStack stack) {
        // A newly swapped wand may still carry the previous focus's charge until its next inventory tick.
        return stack.getItem() instanceof IWand && stack.hasTag() && stack.getTag().getInt(IWand.SOULCOST) != 0
                && IWand.getFocus(stack).getItem() instanceof InscribedFocus;
    }

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat stats) {
        if (!(caster instanceof Player player)) return;
        InteractionHand hand;
        if (player.getMainHandItem() == staff) hand = InteractionHand.MAIN_HAND;
        else if (player.getOffhandItem() == staff) hand = InteractionHand.OFF_HAND;
        else return;
        ItemStack focus = IWand.getFocus(staff);
        if (!(focus.getItem() instanceof InscribedFocus)) return;
        if (!focus.hasTag()) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.inscribed_focus.blank"), true);
            return;
        }
        SpellCaster inscription = new SpellCaster(focus.getTag()) {
            @Override
            public SpellResolver getSpellResolver(SpellContext context, Level world, LivingEntity entity, InteractionHand usedHand) {
                return new SoulResolver(context, player);
            }
        };
        if (inscription.getSpell().getCastMethod() == null) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.inscribed_focus.blank"), true);
            return;
        }
        inscription.castSpell(level, player, hand, Component.translatable("ars_nouveau.invalid_spell"));
    }

    private static final class SoulResolver extends SpellResolver {
        private final Player player;
        private final int cost;

        SoulResolver(SpellContext context, Player player) {
            super(context);
            this.player = player;
            this.cost = Math.max(0, spell.getCost());
        }

        @Override protected boolean enoughMana(LivingEntity entity) {
            if (player.isCreative() || cost == 0 || SEHelper.getSoulsAmount(player, cost)) return true;
            player.displayClientMessage(Component.translatable("item.goety_outlands.inscribed_focus.need_souls", cost), true);
            return false;
        }

        @Override public void expendMana() {
            if (!player.isCreative() && cost > 0) SEHelper.decreaseSoulsNoDiscount(player, cost);
        }

        @Override public SpellResolver getNewResolver(SpellContext context) {
            SoulResolver child = new SoulResolver(context, player);
            child.previousResolver = this;
            return child;
        }
    }
}
