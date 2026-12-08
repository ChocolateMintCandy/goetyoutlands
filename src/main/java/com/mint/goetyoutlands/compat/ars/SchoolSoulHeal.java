package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.SoulShockwaveParticleOption;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.common.magic.spells.SoulHealSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.MobUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHeal;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolSoulHeal {
    private SchoolSoulHeal() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveHeal(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectHeal.INSTANCE || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer caster)
                || !(event.context.getCasterTool().getItem() instanceof SpellBook) || !EffectHeal.INSTANCE.isRealPlayer(caster)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != caster
                || !GoetySchoolGlyphs.MAGIC.isEnabled() || !event.spellStats.hasBuff(GoetySchoolGlyphs.MAGIC)
                || !(ModSpells.SOUL_HEAL instanceof SoulHealSpell soulHeal)) return;

        event.setCanceled(true); // Ars continues the suffix on the original self hit, not on the healing recipients.
        if (!caster.isAlive() || caster.serverLevel() != level) return;

        SpellStat base = soulHeal.defaultStats();
        int potency = Math.max(1, (int) (base.getPotency() + event.spellStats.getAmpMultiplier()));
        int upper = (int) Math.min(Integer.MAX_VALUE, (long) SpellConfig.SoulHealAmount.get() * potency);
        float amount = 1.0F + level.getRandom().nextInt(upper);
        double range = 8.0D * base.getRadius();

        // Goety considers the caster their own ally. Heal them explicitly and exclude them from the area pass.
        healOnce(soulHeal, level, caster, amount);
        for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                other -> other != caster && other.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(other)
                        && (MobUtil.areAllies(caster, other) || MobUtil.getOwner(other) == caster))) {
            healOnce(soulHeal, level, ally, amount);
        }
        level.sendParticles(new SoulShockwaveParticleOption(), caster.getX(), caster.getY() + 0.5D, caster.getZ(), 0, 0, 0, 0, 0);
        soulHeal.playSound(level, caster, ModSounds.SOUL_HEAL.get());
    }

    private static void healOnce(SoulHealSpell spell, ServerLevel level, LivingEntity recipient, float amount) {
        recipient.heal(amount);
        spell.healParticles(recipient, level);
    }
}
