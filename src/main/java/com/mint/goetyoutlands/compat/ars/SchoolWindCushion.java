package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.util.Cushion;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.EventQueue;
import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSlowfall;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.lang.ref.WeakReference;
import java.util.Set;

public final class SchoolWindCushion {
    private static final Set<AbstractAugment> ALLOWED = Set.of(AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolWindCushion() {}

    static boolean matches(Spell spell, int index) {
        return GoetySchoolGlyphs.markedSchoolAt(spell, index, EffectSlowfall.INSTANCE, GoetySchoolGlyphs.WIND, ALLOWED);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveSlowfall(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectSlowfall.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !matches(event.spell, event.context.getCurrentIndex() - 1)) return;
        var impact = GoetySchoolGlyphs.windHit(event);
        if (impact == null) return;
        event.setCanceled(true);
        if (!impact.mayPlace(level, owner)) return;
        var cushion = new Cushion(ModEntityType.CUSHION.get(), level);
        Vec3 origin = impact.origin();
        cushion.setPos(origin);
        // The host settles even an airborne hit onto the surface below. Check that destination as well.
        var ground = level.clip(new ClipContext(origin, new Vec3(origin.x, level.getMinBuildHeight(), origin.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cushion));
        if (ground.getType() == HitResult.Type.BLOCK && ground.getDirection() == Direction.UP
                && (!GoetySchoolGlyphs.mayAffectBlock(level, owner, ground.getBlockPos())
                || !GoetySchoolGlyphs.mayAffectBlock(level, owner, ground.getBlockPos().above()))) return;
        var base = ModSpells.CUSHION.defaultStats();
        double dur = event.spellStats.getDurationMultiplier();
        cushion.setRadius((int) base.getRadius());
        cushion.increaseLifeSpan(base.getDuration());
        int extra = 0;
        if (dur < 0) {
            cushion.lifeTicks = Mth.clamp(cushion.lifeTicks + (int) Math.round(60.0 * dur), 40, cushion.lifeTicks);
        } else if (dur > 0) {
            extra = Math.min(600, (int) Math.round(100.0 * dur));
        }
        if (level.addFreshEntity(cushion)) {
            if (extra > 0) EventQueue.getServerInstance().addEvent(new KeepAlive(cushion, extra));
            ModSpells.CUSHION.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
        }
    }

    private static final class KeepAlive implements ITimedEvent {
        private static final int ACTIVE_LIMIT = 180;
        private final WeakReference<Cushion> ref;
        private int extra;

        private KeepAlive(Cushion cushion, int extra) {
            this.ref = new WeakReference<>(cushion);
            this.extra = extra;
        }

        @Override
        public void tick(boolean serverSide) {
            if (!serverSide) return;
            Cushion cushion = ref.get();
            if (cushion == null || cushion.isRemoved() || !cushion.isAlive()) {
                extra = 0;
                return;
            }
            if (cushion.lifeTicks > 0 && cushion.lifeTicks < ACTIVE_LIMIT) {
                cushion.lifeTicks++;
                extra--;
            }
        }

        @Override
        public boolean isExpired() {
            return extra <= 0;
        }
    }
}
