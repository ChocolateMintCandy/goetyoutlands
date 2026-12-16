package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.util.UpdraftBlast;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Set;

public final class SchoolUpdraft {
    private static final String AFTER_DELAY = goety_outlands.MOD_ID + ":updraft_after_delay";
    private static final int HOST_PULSE_TICK = 20;
    private static final Set<AbstractAugment> LAUNCH_ALLOWED = Set.of(AugmentAOE.INSTANCE, AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE);

    private SchoolUpdraft() {}

    static boolean matches(Spell spell, int launch) {
        if (!GoetySchoolGlyphs.markedSchoolAt(spell, launch, EffectLaunch.INSTANCE, GoetySchoolGlyphs.WIND, LAUNCH_ALLOWED)) return false;
        int j = launch - 1;
        while (j >= 1 && spell.recipe.get(j) instanceof AbstractAugment aug) {
            if (!aug.isEnabled() || (aug != AugmentExtendTime.INSTANCE && aug != AugmentDurationDown.INSTANCE)) return false;
            j--;
        }
        return j >= 1 && spell.recipe.get(j) == EffectDelay.INSTANCE && EffectDelay.INSTANCE.isEnabled();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterDelay(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectDelay.INSTANCE || !(event.world instanceof ServerLevel)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int next = event.context.getCurrentIndex();
        while (next < event.spell.recipe.size() && event.spell.recipe.get(next) instanceof AbstractAugment) next++;
        if (!matches(event.spell, next) || GoetySchoolGlyphs.windHit(event) == null) return;
        var wait = event.context.getDelayedSpellEvent();
        if (wait != null && wait.result == event.rayTraceResult && wait.resolver == event.resolver && event.context.isDelayed())
            event.context.tag.putInt(AFTER_DELAY, next);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveLaunch(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectLaunch.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int i = event.context.getCurrentIndex() - 1;
        if (!matches(event.spell, i)) return;
        var impact = GoetySchoolGlyphs.windHit(event);
        if (impact == null) return;
        event.setCanceled(true);
        // A vetoed Delay or Launch cannot arm a blast; later glyphs still receive the book's own hit.
        if (event.context.tag.getInt(AFTER_DELAY) != i) return;
        event.context.tag.remove(AFTER_DELAY);
        if (!impact.mayPlace(level, owner)) return;
        var pos = impact.origin();
        var blast = new UpdraftBlast(level, pos.x, pos.y, pos.z);
        blast.setOwner(owner);
        var stats = event.spellStats;
        blast.setAreaOfEffect((float) Mth.clamp(ModSpells.UPDRAFT.defaultStats().getRadius() + stats.getAoeMultiplier(), 0.5, 10.0));
        float baseDamage = SpellConfig.UpdraftBlastDamage.get().floatValue() * WandUtil.damageMultiply();
        blast.setDamage(Math.max(1.0F, baseDamage + (float) stats.getAmpMultiplier()));
        // Ars already ran the warning. Let the host's next real server tick select victims and deal its configured damage.
        blast.tickCount = HOST_PULSE_TICK - 1;
        level.addFreshEntity(blast);
    }
}
