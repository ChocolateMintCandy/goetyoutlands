package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import com.hollingsworth.arsnouveau.api.ArsNouveauAPI;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellCaster;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectBlink;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectColdSnap;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCrush;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCut;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFangs;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGravity;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIntangible;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPhantomBlock;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPull;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRotate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectToss;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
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
                context.tag.putBoolean(GoetySchoolGlyphs.INSCRIBED_CAST_TAG, true);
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
                    || !effect.compatibleAugments.contains(amplify)
                    || shouldSkipSchoolAmplify(stored, i, effect)) continue;
            Spell candidate = stored.clone().add(amplify, 2, i + 1);
            if (validator.validate(candidate.recipe).isEmpty()) return candidate;
            candidate.recipe.remove(i + 1);
            if (validator.validate(candidate.recipe).isEmpty()) return candidate;
        }
        return stored;
    }

    private static boolean shouldSkipSchoolAmplify(Spell spell, int index, AbstractEffect effect) {
        if (effect == EffectToss.INSTANCE) {
            if (index + 1 >= spell.recipe.size()) return false;
            var next = spell.recipe.get(index + 1);
            if (index == GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.ILL)
                    && next == EffectCut.INSTANCE
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, index + 1, GoetySchoolGlyphs.ILL)) {
                return true;
            }
            return index == GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.GEOMANCY)
                    && next == EffectGravity.INSTANCE
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, index + 1, GoetySchoolGlyphs.GEOMANCY);
        }
        if (effect == EffectIntangible.INSTANCE) {
            return index == GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.FROST)
                    && index + 1 < spell.recipe.size() && spell.recipe.get(index + 1) == EffectColdSnap.INSTANCE
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, index + 1, GoetySchoolGlyphs.FROST);
        }
        if (effect == EffectFreeze.INSTANCE) {
            return index == GoetySchoolGlyphs.frostProjectileStart(spell) && GoetySchoolGlyphs.plainFrostFreeze(spell, index);
        }
        if (effect == EffectCrush.INSTANCE) {
            return spell.getCastMethod() == MethodTouch.INSTANCE
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, index, GoetySchoolGlyphs.GEOMANCY);
        }
        if (effect == EffectBlink.INSTANCE) {
            return GoetySchoolGlyphs.hasSchoolAugmentAt(spell, index, GoetySchoolGlyphs.VOID);
        }
        if (effect == EffectRotate.INSTANCE) {
            if (spell.getCastMethod() == MethodSelf.INSTANCE) {
                int next = nextNonDelayEffect(spell, index);
                if (next >= 0 && spell.recipe.get(next) == EffectPhantomBlock.INSTANCE
                        && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, next, GoetySchoolGlyphs.MAGIC)) {
                    return true;
                }
            }
            return index == GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.WIND)
                    && index + 1 < spell.recipe.size() && spell.recipe.get(index + 1) == EffectPull.INSTANCE
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, index + 1, GoetySchoolGlyphs.WIND);
        }
        if (effect == EffectGravity.INSTANCE) {
            int next = nextNonDelayEffect(spell, index);
            if (next < 0) return false;
            var payload = spell.recipe.get(next);
            if (payload == EffectFreeze.INSTANCE && GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.FROST) >= 0
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, next, GoetySchoolGlyphs.FROST)) {
                return true;
            }
            return payload == EffectFangs.INSTANCE && GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.ILL) >= 0
                    && GoetySchoolGlyphs.hasSchoolAugmentAt(spell, next, GoetySchoolGlyphs.ILL);
        }
        return false;
    }

    private static int nextNonDelayEffect(Spell spell, int effectIndex) {
        int i = effectIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractEffect ? i : -1;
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
