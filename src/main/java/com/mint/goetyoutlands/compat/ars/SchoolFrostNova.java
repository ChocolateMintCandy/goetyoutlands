package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.ModParticleTypes;
import com.Polarice3.Goety.client.particles.ShockwaveParticleOption;
import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.Polarice3.Goety.utils.RandomUtil;
import com.Polarice3.Goety.utils.SpellExplosion;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolFrostNova {
    private SchoolFrostNova() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveExplosion(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectExplosion.INSTANCE || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !GoetySchoolGlyphs.FROST.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int i = event.context.getCurrentIndex() - 1;
        if (i < 0 || i >= event.spell.recipe.size() || event.spell.recipe.get(i) != EffectExplosion.INSTANCE) return;
        boolean frost = false;
        for (i++; i < event.spell.recipe.size() && event.spell.recipe.get(i) instanceof AbstractAugment aug; i++) {
            if (aug == GoetySchoolGlyphs.FROST) frost = true;
            else if (aug != AugmentAmplify.INSTANCE && aug != AugmentDampen.INSTANCE && aug != AugmentAOE.INSTANCE) return;
        }
        if (!frost) return;
        event.setCanceled(true);
        if (owner.isAlive() && owner.serverLevel() == level) nova(level, owner, event.spellStats);
    }

    private static void nova(ServerLevel level, ServerPlayer owner, SpellStats stats) {
        // The wand's SpellResult also re-aims and writes a focus cooldown. Only its ordinary nova belongs to Self.
        var spell = ModSpells.FROST_NOVA;
        var base = spell.defaultStats();
        var explosion = EffectExplosion.INSTANCE;
        double amp = stats.getAmpMultiplier();
        float radius = (float) Math.max(1, base.getRadius() + explosion.AOE_BONUS.get() * stats.getAoeMultiplier()
                + explosion.AMP_VALUE.get() * amp - 0.5 * stats.getBuffCount(AugmentDampen.INSTANCE));
        float multiplier = WandUtil.damageMultiply();
        float min = SpellConfig.FrostNovaDamage.get().floatValue() * multiplier;
        float max = SpellConfig.FrostNovaMaxDamage.get().floatValue() * multiplier;
        float rolled = Mth.clamp(min + RandomUtil.nextInt(level.random, (int) (max - min)), min, max);
        int ticks = MathHelper.secondsToTicks(5) * base.getDuration();
        new SpellExplosion(level, owner, ModDamageSource.directFreeze(owner), owner.blockPosition(), radius, Math.max(1, rolled + (float) amp)) {
            @Override public void explodeHurt(Entity target, DamageSource source, double x, double y, double z, double seen, float dealt) {
                // SpellExplosion already excludes the owner and its allies, and never edits blocks.
                if (!(target instanceof LivingEntity living) || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(living)) return;
                super.explodeHurt(target, source, x, y, z, seen, dealt);
                living.addEffect(new MobEffectInstance(GoetyEffects.FREEZING.get(), ticks));
            }
        };
        double y = owner.getY() + 0.5;
        level.sendParticles(new ShockwaveParticleOption(0, radius * 2, 1), owner.getX(), y, owner.getZ(), 0, 0, 0, 0, 0);
        level.sendParticles(ModParticleTypes.FROST_NOVA.get(), owner.getX(), y, owner.getZ(), 48, 0, 0, 0, 0.5);
        spell.playSound(level, owner, ModSounds.ICE_CHUNK_HIT.get(), 1, 0.5F);
    }
}
