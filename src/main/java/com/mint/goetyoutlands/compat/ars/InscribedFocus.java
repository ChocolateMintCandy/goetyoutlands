package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.items.magic.MagicFocus;
import com.Polarice3.Goety.utils.FocusReservation;
import com.Polarice3.Goety.utils.ItemHelper;
import com.hollingsworth.arsnouveau.api.ArsNouveauAPI;
import com.hollingsworth.arsnouveau.api.item.IScribeable;
import com.hollingsworth.arsnouveau.api.spell.ISpellCaster;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellCaster;
import com.hollingsworth.arsnouveau.api.util.CasterUtil;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.items.SpellParchment;
import com.hollingsworth.arsnouveau.common.util.PortUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Scribeable, but not itself a handheld Ars casting tool. */
public final class InscribedFocus extends MagicFocus implements IScribeable {
    public InscribedFocus() { super(new InscribedFocusSpell()); }

    @Override
    public boolean onScribe(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack focus) {
        ItemStack source = player.getItemInHand(hand);
        if (!(source.getItem() instanceof SpellBook || source.getItem() instanceof SpellParchment)) return false;
        if (level.isClientSide) return false;
        ISpellCaster from = CasterUtil.getCaster(source);
        Spell spell = from.getSpell();
        if (spell.getCastMethod() == null || !ArsNouveauAPI.getInstance().getSpellCastingSpellValidator().validate(spell.recipe).isEmpty()) {
            PortUtil.sendMessageNoSpam(player, Component.translatable("ars_nouveau.invalid_spell"));
            return false;
        }
        SpellCaster to = new SpellCaster(focus);
        to.setSpell(spell);
        to.setFlavorText(from.getFlavorText());
        to.setSpellHidden(from.isSpellHidden());
        to.setHiddenRecipe(from.getHiddenRecipe());
        if (level.getBlockEntity(pos) != null) level.getBlockEntity(pos).setChanged();
        PortUtil.sendMessageNoSpam(player, Component.translatable("ars_nouveau.set_spell"));
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        int baseCost = 0;
        if (stack.hasTag()) {
            SpellCaster caster = new SpellCaster(stack.getTag());
            Spell spell = caster.getSpell();
            if (!spell.isEmpty()) {
                if (!spell.name.isBlank()) lines.add(Component.literal(spell.name));
                if (!caster.isSpellHidden()) lines.add(Component.literal(spell.getDisplayString()));
                baseCost = Math.max(0, spell.getCost());
            }
        }
        lines.add(Component.translatable("info.goety.focus.cost", baseCost));
        lines.add(Component.translatable("info.goety.focus.spellType", getSpell().getSpellType().getName()));
        if (FocusReservation.isReserved(stack)) lines.add(Component.translatable("info.goety.focus.reserved").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.goety.focus.info").withStyle(ChatFormatting.BLUE, ChatFormatting.UNDERLINE));
        ItemHelper.addOnShift(lines, () -> addInformationAfterShift(lines));
    }
}
