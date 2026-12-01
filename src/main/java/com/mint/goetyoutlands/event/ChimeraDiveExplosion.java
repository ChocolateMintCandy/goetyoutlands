package com.mint.goetyoutlands.event;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Predicate;

/** Mark only the servant's dive. Ordinary explosions (including the Ars boss's) are untouched. */
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class ChimeraDiveExplosion {
    public static void detonate(ServerLevel level, LivingEntity diver, Predicate<LivingEntity> enemy) {
        DamageSource source = new ImpactSource(diver, enemy);
        level.explode(diver, source, null, diver.getX() + .5, diver.getY(), diver.getZ() + .5,
                4.5F, false, Level.ExplosionInteraction.NONE);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void filter(ExplosionEvent.Detonate event) {
        if (event.getExplosion().getDamageSource() instanceof ImpactSource source) {
            // Filtering before vanilla computes exposure also prevents knockback and player impulse packets.
            event.getAffectedEntities().removeIf(e -> !(e instanceof LivingEntity living) || !source.enemy.test(living));
        }
    }

    private static final class ImpactSource extends DamageSource {
        final Predicate<LivingEntity> enemy;
        ImpactSource(LivingEntity diver, Predicate<LivingEntity> enemy) {
            super(diver.damageSources().explosion(diver, diver).typeHolder(), diver, diver);
            this.enemy = enemy;
        }
    }

    private ChimeraDiveExplosion() { }
}
