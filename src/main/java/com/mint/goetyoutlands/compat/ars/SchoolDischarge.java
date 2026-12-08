package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.ShockwaveParticleOption;
import com.Polarice3.Goety.client.particles.SphereExplodeParticleOption;
import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.ColorUtil;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.Polarice3.Goety.utils.RandomUtil;
import com.Polarice3.Goety.utils.SpellExplosion;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolDischarge {
    private static final ColorUtil COLOR = new ColorUtil(0xfef597);

    private SchoolDischarge() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveExplosion(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectExplosion.INSTANCE || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !MethodSelf.INSTANCE.isEnabled() || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.singleSchoolEffect(event, GoetySchoolGlyphs.STORM)
                || event.spell.recipe.get(1) instanceof AbstractAugment
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner) return;
        event.setCanceled(true);
        if (owner.isAlive() && owner.serverLevel() == level) pulse(level, owner);
    }

    private static void pulse(ServerLevel level, ServerPlayer owner) {
        // SpellResult reads enchanted foci even from the other hand. Roll the ordinary discharge once for the whole pulse.
        var spell = ModSpells.DISCHARGE;
        float radius = (float) spell.defaultStats().getRadius();
        float scale = WandUtil.damageMultiply();
        float min = SpellConfig.DischargeDamage.get().floatValue() * scale;
        float max = SpellConfig.DischargeMaxDamage.get().floatValue() * scale;
        float damage = Mth.clamp(min + RandomUtil.nextInt(level.random, (int) (max - min)), min, max);
        new SpellExplosion(level, owner, ModDamageSource.directShock(owner), owner.blockPosition(), radius, damage) {
            @Override public void explodeHurt(Entity target, DamageSource source, double x, double y, double z, double seen, float dealt) {
                if (!(target instanceof LivingEntity living)) return;
                super.explodeHurt(target, source, x, y, z, seen, dealt);
                float chance = level.isThundering() && level.isRainingAt(living.blockPosition()) ? 0.30F : 0.05F;
                if (level.random.nextFloat() <= chance)
                    living.addEffect(new MobEffectInstance(GoetyEffects.SPASMS.get(), MathHelper.secondsToTicks(5)));
            }
        };
        double y = owner.getY() + 0.5;
        level.sendParticles(new ShockwaveParticleOption(COLOR.red(), COLOR.green(), COLOR.blue()), owner.getX(), y, owner.getZ(), 0, 0, 0, 0, 0);
        level.sendParticles(new SphereExplodeParticleOption(COLOR.red(), COLOR.green(), COLOR.blue(), radius, 1), owner.getX(), y, owner.getZ(), 1, 0, 0, 0, 0);
        spell.playSound(level, owner, ModSounds.REDSTONE_EXPLODE.get(), 2, 1);
    }
}
