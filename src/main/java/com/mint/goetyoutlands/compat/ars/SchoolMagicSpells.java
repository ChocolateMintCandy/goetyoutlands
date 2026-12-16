package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.ModParticleTypes;
import com.Polarice3.Goety.client.particles.ShockwaveParticleOption;
import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.common.magic.spells.BulwarkSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.ColorUtil;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.MiscCapHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHex;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectInfuse;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPhantomBlock;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRotate;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Set;

/**
 * Magic-school linkages completing the Magic roster:
 * - Iron Hide: Self -> Infuse + MAGIC
 * - Bulwark:   Self -> Rotate -> [Delay] -> Conjure Mageblock + MAGIC
 * - Weakening: Self -> Hex + MAGIC
 */
public final class SchoolMagicSpells {
    private static final String BULWARK_CROUCH = goety_outlands.MOD_ID + ":magic_bulwark_crouch";
    private static final String BULWARK_ARMED = goety_outlands.MOD_ID + ":magic_bulwark_armed";

    private static final Set<AbstractAugment> IRON_HIDE_ALLOWED = Set.of(
            AugmentAOE.INSTANCE, AugmentExtendTime.INSTANCE);
    private static final Set<AbstractAugment> BULWARK_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);
    private static final Set<AbstractAugment> WEAKENING_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolMagicSpells() {}

    // --- Matchers ---

    private static int phantomAfterRotate(Spell spell, int rotateIndex) {
        if (rotateIndex < 1 || rotateIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectRotate.INSTANCE.isEnabled() || spell.recipe.get(rotateIndex) != EffectRotate.INSTANCE) return -1;
        int i = rotateIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectPhantomBlock.INSTANCE, GoetySchoolGlyphs.MAGIC, BULWARK_ALLOWED) ? i : -1;
    }

    private static boolean isBulwarkPhantom(Spell spell, int phantomIndex) {
        int i = phantomIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return phantomAfterRotate(spell, i) == phantomIndex;
    }

    private static boolean hasBulwark(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (phantomAfterRotate(spell, i) >= 0) return true;
        }
        return false;
    }

    // --- Event Listeners ---

    @SubscribeEvent
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.MAGIC.isEnabled()
                && GoetySchoolGlyphs.rootPlayerBook(event.context, owner) && hasBulwark(event.spell)) {
            event.context.tag.putBoolean(BULWARK_CROUCH, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.MAGIC.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        var effect = event.resolveEffect;

        if (effect == EffectInfuse.INSTANCE && event.spell.getCastMethod() == MethodSelf.INSTANCE
                && event.rayTraceResult instanceof EntityHitResult hit && hit.getEntity() == owner
                && GoetySchoolGlyphs.markedSchoolAt(event.spell, idx, EffectInfuse.INSTANCE, GoetySchoolGlyphs.MAGIC, IRON_HIDE_ALLOWED)) {
            event.setCanceled(true); // Never consume potions, flasks, or potion jars.
            if (owner.isAlive() && owner.serverLevel() == level) castIronHide(level, owner, event.spellStats);
            return;
        }

        if (effect == EffectRotate.INSTANCE) {
            int phantomIdx = phantomAfterRotate(event.spell, idx);
            if (phantomIdx < 0) return;
            event.setCanceled(true); // Never spin the caster for a Bulwark phrase.
            event.context.tag.remove(BULWARK_ARMED);
            if (event.rayTraceResult instanceof EntityHitResult hit && hit.getEntity() == owner) {
                event.context.tag.putInt(BULWARK_ARMED, phantomIdx);
            }
            return;
        }

        if (effect == EffectPhantomBlock.INSTANCE && isBulwarkPhantom(event.spell, idx)) {
            event.setCanceled(true); // Never conjure mageblocks for a Bulwark phrase.
            int armed = event.context.tag.getInt(BULWARK_ARMED);
            event.context.tag.remove(BULWARK_ARMED);
            if (armed == idx && event.rayTraceResult instanceof EntityHitResult hit && hit.getEntity() == owner
                    && owner.isAlive() && owner.serverLevel() == level) {
                castBulwark(level, owner, event.spellStats, event.context.tag.getBoolean(BULWARK_CROUCH));
            }
            return;
        }

        if (effect == EffectHex.INSTANCE && event.spell.getCastMethod() == MethodSelf.INSTANCE
                && event.rayTraceResult instanceof EntityHitResult hit && hit.getEntity() == owner
                && GoetySchoolGlyphs.markedSchoolAt(event.spell, idx, EffectHex.INSTANCE, GoetySchoolGlyphs.MAGIC, WEAKENING_ALLOWED)) {
            event.setCanceled(true); // Never apply Ars Hex to the caster.
            if (owner.isAlive() && owner.serverLevel() == level) castWeakening(level, owner, event.spellStats);
        }
    }

    // --- Spell Implementations ---

    private static void castIronHide(ServerLevel level, ServerPlayer owner, SpellStats stats) {
        int minutes = Math.max(1, 1 + (int) Math.round(stats.getDurationMultiplier()));
        int ticks = MathHelper.minutesToTicks(minutes);
        owner.addEffect(new MobEffectInstance(GoetyEffects.IRON_HIDE.get(), ticks, 0, false, false, true));
        if (stats.getAoeMultiplier() > 0) {
            double range = 8.0D * stats.getAoeMultiplier();
            for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                    other -> other != owner && other.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(other)
                            && (MobUtil.areAllies(owner, other) || MobUtil.getOwner(other) == owner))) {
                ally.addEffect(new MobEffectInstance(GoetyEffects.IRON_HIDE.get(), ticks, 0, false, false, true));
            }
        }
        ModSpells.IRON_HIDE.playSound(level, owner, ModSounds.IRON_HIDE.get());
    }

    private static void castBulwark(ServerLevel level, ServerPlayer owner, SpellStats stats, boolean crouching) {
        int amount = Math.max(1, SpellConfig.BulwarkShieldAmount.get() + (int) Math.round(stats.getAmpMultiplier()));
        double durMult = stats.getDurationMultiplier();
        int baseTime = SpellConfig.BulwarkShieldTime.get();
        int duration = durMult >= 0
                ? (int) Math.round(baseTime * Math.min(4.0, 1.0 + durMult))
                : Math.max(200, (int) Math.round(baseTime / (1.0 - durMult)));

        LivingEntity target = ModSpells.BULWARK instanceof BulwarkSpell bulwark ? bulwark.getTarget(owner) : null;
        if (crouching && target != null) {
            if (MobUtil.areAllies(target, owner)) {
                MiscCapHelper.setShields(target, amount);
                MiscCapHelper.setShieldTime(target, duration);
            }
        } else {
            MiscCapHelper.setShields(owner, amount);
            MiscCapHelper.setShieldTime(owner, duration);
        }
        ModSpells.BULWARK.playSound(level, owner, ModSounds.SHIELD_UP.get(), 3.0F, owner.getVoicePitch());
    }

    private static void castWeakening(ServerLevel level, ServerPlayer owner, SpellStats stats) {
        SpellStat base = ModSpells.WEAKENING.defaultStats();
        int radius = Math.max(1, (int) base.getRadius());
        int potency = Math.max(0, (int) Math.round(stats.getAmpMultiplier()));
        int durationSeconds = Math.max(1, (int) Math.round(base.getDuration() + EffectHex.INSTANCE.EXTEND_TIME.get() * stats.getDurationMultiplier()));
        int ticks = MathHelper.secondsToTicks(durationSeconds);

        ColorUtil colorUtil = new ColorUtil(ChatFormatting.LIGHT_PURPLE);
        level.sendParticles(new ShockwaveParticleOption(colorUtil.red, colorUtil.green, colorUtil.blue, radius, 1, true),
                owner.getX(), owner.getY() + 0.25F, owner.getZ(), 0, 0, 0, 0, 0);
        for (int i = -radius; i < radius; ++i) {
            for (int k = -radius; k < radius; ++k) {
                BlockPos blockPos = owner.blockPosition().offset(i, 0, k);
                if (level.random.nextFloat() <= 0.25F) {
                    level.sendParticles(ModParticleTypes.SPELL_SQUARE.get(),
                            blockPos.getX(), blockPos.getY(), blockPos.getZ(),
                            0, colorUtil.red(), colorUtil.green(), colorUtil.blue(), 0.5F);
                }
            }
        }
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius))) {
            if (living != owner && living.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(living)
                    && !MobUtil.areAllies(owner, living)) {
                living.addEffect(new MobEffectInstance(GoetyEffects.SAPPED.get(), ticks, potency + 4));
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, potency));
                living.playSound(ModSounds.WEAKEN_CURSE.get());
            }
        }
        ModSpells.WEAKENING.playSound(level, owner, 2.0F, 1.0F);
    }
}
