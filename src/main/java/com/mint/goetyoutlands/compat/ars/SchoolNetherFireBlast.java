package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.ModParticleTypes;
import com.Polarice3.Goety.client.particles.ShockwaveParticleOption;
import com.Polarice3.Goety.client.particles.SphereExplodeParticleOption;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.ColorUtil;
import com.Polarice3.Goety.utils.CuriosFinder;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolNetherFireBlast {
    private static final ColorUtil FLAME = new ColorUtil(0xdd9c16);

    private SchoolNetherFireBlast() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveExplosion(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectExplosion.INSTANCE || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !GoetySchoolGlyphs.NETHER.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || SchoolNetherSpells.claims(event)) return;
        int index = event.context.getCurrentIndex() - 1;
        if (index < 0 || index >= event.spell.recipe.size() || event.spell.recipe.get(index) != EffectExplosion.INSTANCE) return;
        boolean marked = false;
        for (int i = index + 1; i < event.spell.recipe.size() && event.spell.recipe.get(i) instanceof AbstractAugment aug; i++) {
            if (aug == GoetySchoolGlyphs.NETHER) marked = true;
            else if (aug != AugmentAOE.INSTANCE && aug != AugmentAmplify.INSTANCE && aug != AugmentDampen.INSTANCE) return;
        }
        if (!marked) return; // In particular, don't take over an extraction or another school's explosion.
        event.setCanceled(true);
        if (owner.isAlive() && owner.serverLevel() == level) blast(level, owner, event.spellStats);
    }

    private static void blast(ServerLevel level, ServerPlayer owner, SpellStats stats) {
        // FireBlastSpell.SpellResult reads the other hand's enchanted focus (even half a potency point).
        // Use its actual damage/ally/push primitive without borrowing that focus or an infernal staff's bonus.
        var spell = ModSpells.FIRE_BLAST;
        var explosion = EffectExplosion.INSTANCE;
        double amp = stats.getAmpMultiplier();
        float radius = (float) Math.max(1, spell.defaultStats().getRadius() + explosion.AOE_BONUS.get() * stats.getAoeMultiplier()
                + explosion.AMP_VALUE.get() * amp - 0.5 * stats.getBuffCount(AugmentDampen.INSTANCE));
        float multiplier = WandUtil.damageMultiply();
        float min = SpellConfig.FireBlastDamage.get().floatValue() * multiplier;
        float max = SpellConfig.FireBlastMaxDamage.get().floatValue() * multiplier;
        float rolled = Mth.clamp(min + RandomUtil.nextInt(level.random, (int) (max - min)), min, max);
        float damage = Math.max(Math.min(1, min), rolled + (float) amp);
        DamageSource source = CuriosFinder.hasUnholySet(owner) ? ModDamageSource.hellfire(owner, owner)
                : CuriosFinder.hasNetherRobe(owner) ? ModDamageSource.magicFireBreath(owner, owner) : ModDamageSource.fireBreath(owner, owner);
        new SpellExplosion(level, owner, source, owner.blockPosition(), radius, damage) {
            @Override public void explodeHurt(Entity target, DamageSource src, double x, double y, double z, double seen, float dealt) {
                if (!(target instanceof LivingEntity living)) return;
                super.explodeHurt(target, src, x, y, z, seen, dealt);
                if (!living.fireImmune()) living.setSecondsOnFire(5);
            }
        };
        double y = owner.getY() + 0.5;
        level.sendParticles(new ShockwaveParticleOption(FLAME.red(), FLAME.green(), FLAME.blue(), radius, 1, true), owner.getX(), y, owner.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(new SphereExplodeParticleOption(FLAME.red(), FLAME.green(), FLAME.blue(), radius, 1), owner.getX(), y, owner.getZ(), 1, 0, 0, 0, 0);
        for (int i = level.random.nextIntBetweenInclusive(4, 8); i > 0; i--) {
            var pos = owner.position().add(0, 0.5, 0).offsetRandom(level.random, radius);
            level.sendParticles(ModParticleTypes.BIG_FIRE.get(), pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
        }
        spell.playSound(level, owner, SoundEvents.GENERIC_EXPLODE, 2, 1);
        spell.playSound(level, owner, ModSounds.HELL_BLAST_IMPACT.get(), 2, 1);
    }
}
