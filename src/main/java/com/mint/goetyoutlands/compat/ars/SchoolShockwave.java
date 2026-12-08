package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolShockwave {
    private SchoolShockwave() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveExplosion(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectExplosion.INSTANCE || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer player)
                || !(event.context.getCasterTool().getItem() instanceof SpellBook)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != player
                || !GoetySchoolGlyphs.MAGIC.isEnabled() || !event.spellStats.hasBuff(GoetySchoolGlyphs.MAGIC)) return;

        event.setCanceled(true); // Replace this explosion only; Ars keeps the original self hit for the suffix.
        if (!player.isAlive() || player.serverLevel() != level) return;
        ModSpells.SHOCKWAVE.SpellResult(level, player, event.context.getCasterTool(), waveStats(event.spellStats, player));
    }

    private static SpellStat waveStats(SpellStats glyphs, ServerPlayer player) {
        SpellStat wave = ModSpells.SHOCKWAVE.defaultStats();
        EffectExplosion explosion = EffectExplosion.INSTANCE;
        double power = glyphs.getAmpMultiplier(); // Dampen already contributes negative amplification.
        double radius = wave.getRadius() + explosion.AOE_BONUS.get() * glyphs.getAoeMultiplier()
                + explosion.AMP_VALUE.get() * power - 0.5 * glyphs.getBuffCount(AugmentDampen.INSTANCE);
        wave.setRadius((int) Math.max(1.0, radius)); // Goety resolves the shockwave in whole blocks.

        // Zero damage makes Goety switch to its generic explosion damage formula, rather than a weaker wave.
        int minDamage = (int) (SpellConfig.ShockwaveDamage.get() * WandUtil.damageMultiply());
        wave.increasePotency(Math.max((int) power, -Math.max(0, minDamage - 1)));
        if (WandUtil.enchantedFocus(player)) {
            // SpellResult adds held focus enchantments even when passed a book. Don't borrow the other hand's focus.
            wave.increaseRadius(-WandUtil.getLevels(ModEnchantments.RADIUS.get(), player));
            wave.increasePotency(-WandUtil.getPotencyLevel(player));
        }
        return wave;
    }
}
