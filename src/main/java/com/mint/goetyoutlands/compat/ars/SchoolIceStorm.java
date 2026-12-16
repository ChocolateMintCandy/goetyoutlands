package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.IceStorm;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectColdSnap;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIntangible;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Set;

public final class SchoolIceStorm {
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "ice_storm_book");
    private static final Set<AbstractAugment> COLD_SNAP_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolIceStorm() {}

    private static final class CastState implements IContextAttachment {
        boolean sounded;
        @Override public ResourceLocation id() { return CAST; }
    }

    private static int intangibleIndex(Spell spell) {
        int i = GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.FROST);
        if (i < 0 || i + 1 >= spell.recipe.size() || !EffectIntangible.INSTANCE.isEnabled()
                || spell.recipe.get(i) != EffectIntangible.INSTANCE) return -1;
        return GoetySchoolGlyphs.markedSchoolAt(spell, i + 1, EffectColdSnap.INSTANCE, GoetySchoolGlyphs.FROST, COLD_SNAP_ALLOWED) ? i : -1;
    }

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && intangibleIndex(event.spell) >= 0) {
            event.context.attachments.put(CAST, new CastState());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        int intang = intangibleIndex(resolver.spell);
        if (intang < 0) return;
        CastState state = resolver.spellContext.getAttachment(CAST);
        if (state == null) return;

        int speedMod = 0;
        for (int i = 1; i < intang; i++) {
            var part = resolver.spell.recipe.get(i);
            if (part == AugmentAccelerate.INSTANCE) speedMod++;
            else if (part == AugmentDecelerate.INSTANCE) speedMod--;
        }
        int amp = 0, aoe = 0, dur = 0;
        for (int j = intang + 2; j < resolver.spell.recipe.size() && resolver.spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug == AugmentAmplify.INSTANCE) amp++;
            else if (aug == AugmentDampen.INSTANCE) amp--;
            else if (aug == AugmentAOE.INSTANCE) aoe++;
            else if (aug == AugmentExtendTime.INSTANCE) dur++;
            else if (aug == AugmentDurationDown.INSTANCE) dur--;
        }

        Vec3 dir = shot.getDeltaMovement().lengthSqr() > 1.0E-6 ? shot.getDeltaMovement().normalize() : owner.getViewVector(1.0F);
        IceStorm storm = new IceStorm(
                owner.getX() + dir.x * 0.5,
                owner.getEyeY() - 0.2,
                owner.getZ() + dir.z * 0.5,
                dir.x, dir.y, dir.z, level);
        float baseDamage = SpellConfig.IceStormDamage.get().floatValue() * WandUtil.damageMultiply();
        storm.setExtraDamage(Math.max(-baseDamage + 0.5F, (float) (EffectColdSnap.INSTANCE.AMP_VALUE.get() * amp)));
        storm.setDuration(Mth.clamp(dur, 0, 5));
        storm.setRange(Mth.clamp(dur * 2, -6, 10));
        storm.setBoltSpeed(Mth.clamp(speedMod, -4, 6));
        if (aoe > 0) storm.setSize(Mth.clamp(aoe * 0.5F, 0.0F, 3.0F));
        storm.setOwner(owner);

        event.setCanceled(true);
        if (level.addFreshEntity(storm) && !state.sounded) {
            state.sounded = true;
            ModSpells.ICE_STORM.playSound(level, owner, ModSounds.WIND_BLAST.get(), 1.0F, 0.75F);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void cancelFallback(EffectResolveEvent.Pre event) {
        if ((event.resolveEffect != EffectIntangible.INSTANCE && event.resolveEffect != EffectColdSnap.INSTANCE)
                || !(event.world instanceof ServerLevel) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int intang = intangibleIndex(event.spell);
        if (intang < 0) return;
        int index = event.context.getCurrentIndex() - 1;
        if ((event.resolveEffect == EffectIntangible.INSTANCE && index == intang)
                || (event.resolveEffect == EffectColdSnap.INSTANCE && index == intang + 1)) {
            event.setCanceled(true);
        }
    }
}
