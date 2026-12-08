package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.util.UpdraftBlast;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolUpdraft {
    private static final String AFTER_DELAY = goety_outlands.MOD_ID + ":updraft_after_delay";
    private static final int HOST_PULSE_TICK = 20;

    private SchoolUpdraft() {}

    static boolean matches(Spell spell, int launch) {
        return GoetySchoolGlyphs.plainSchoolAt(spell, launch, EffectLaunch.INSTANCE, GoetySchoolGlyphs.WIND)
                && spell.recipe.get(launch - 1) == EffectDelay.INSTANCE && EffectDelay.INSTANCE.isEnabled();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterDelay(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectDelay.INSTANCE || !(event.world instanceof ServerLevel)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int next = event.context.getCurrentIndex();
        if (!matches(event.spell, next) || GoetySchoolGlyphs.windHit(event) == null) return;
        var wait = event.context.getDelayedSpellEvent();
        if (wait != null && wait.result == event.rayTraceResult && wait.resolver == event.resolver && event.context.isDelayed())
            event.context.tag.putInt(AFTER_DELAY, next);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveLaunch(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectLaunch.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.singleSchoolEffect(event, GoetySchoolGlyphs.WIND)) return;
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
        blast.setAreaOfEffect((float) ModSpells.UPDRAFT.defaultStats().getRadius());
        // Ars already ran the warning. Let the host's next real server tick select victims and deal its configured damage.
        blast.tickCount = HOST_PULSE_TICK - 1;
        level.addFreshEntity(blast);
    }
}
