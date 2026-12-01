package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import com.hollingsworth.arsnouveau.api.ArsNouveauAPI;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellCaster;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.mint.goetyoutlands.Register.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class InscribedFocusSpell extends com.Polarice3.Goety.common.magic.Spell {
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
                // Price the inscription, not the extra glyphs in this cast's context.
                return new SoulResolver(context, player, Math.max(0, getSpell().getCost()));
            }
        };
        Spell stored = inscription.getSpell();
        if (stored.getCastMethod() == null) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.inscribed_focus.blank"), true);
            return;
        }
        Spell cast = staff.is(ModItems.SPELLWEAVER_STAFF.get()) ? amplifyFirstEffect(stored) : stored;
        inscription.castSpell(level, player, hand, Component.translatable("ars_nouveau.invalid_spell"), cast);
    }

    private static Spell amplifyFirstEffect(Spell stored) {
        var amplify = AugmentAmplify.INSTANCE;
        if (!amplify.isEnabled()) return stored;
        // Casting validation may ignore augment caps on existing spells. Use scribing rules for the bonus.
        var validator = ArsNouveauAPI.getInstance().getSpellCraftingSpellValidator();
        for (int i = 0; i < stored.recipe.size(); i++) {
            if (!(stored.recipe.get(i) instanceof AbstractEffect effect) || !effect.isEnabled()
                    || !effect.compatibleAugments.contains(amplify)) continue;
            Spell candidate = stored.clone().add(amplify, 2, i + 1);
            if (validator.validate(candidate.recipe).isEmpty()) return candidate;
            candidate.recipe.remove(i + 1);
            if (validator.validate(candidate.recipe).isEmpty()) return candidate;
        }
        return stored;
    }

    private static final class SoulResolver extends SpellResolver {
        private final Player player;
        private final int cost;

        SoulResolver(SpellContext context, Player player, int cost) {
            super(context);
            this.player = player;
            this.cost = cost;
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
            SoulResolver child = new SoulResolver(context, player, cost);
            child.previousResolver = this;
            return child;
        }
    }
}
