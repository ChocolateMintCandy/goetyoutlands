package com.mint.goetyoutlands.event;

import com.mint.goetyoutlands.common.item.TenShadowsArmorItem;
import com.mint.goetyoutlands.common.shadow.ShadowBinding;
import com.mint.goetyoutlands.common.shadow.TenShadowsAdaptation;
import com.mint.goetyoutlands.common.shadow.TenShadowsCountermeasures;
import com.mint.goetyoutlands.common.shadow.TenShadowsEnvironment;
import com.mint.goetyoutlands.common.shadow.TenShadowsStatusResponses;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDrownEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class TenShadowsArmorEvents {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private TenShadowsArmorEvents() {}

    // Only scale the health loss; vanilla has already applied armor, effects and absorption.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void reduceIncomingDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getAmount() > 0.0F)) return;

        int reduction = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (player.getItemBySlot(slot).getItem() instanceof TenShadowsArmorItem armor && armor.getEquipmentSlot() == slot) {
                reduction += TenShadowsArmorItem.DAMAGE_REDUCTION_PERCENT;
            }
        }
        if (ShadowBinding.available(player)) reduction += TenShadowsAdaptation.extraPercent(player, event.getSource());
        else TenShadowsAdaptation.clear(player);
        if (reduction > 0) event.setAmount(event.getAmount() * (1.0F - reduction / 100.0F));
    }

    // Observe only uncanceled, final HP loss. Never award the new layer to the hit that earned it.
    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void recordDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ShadowBinding.available(player)) return;
        float amount = event.getAmount(), health = player.getHealth();
        if (amount > 0 && Float.isFinite(amount) && health - amount < health) {
            TenShadowsAdaptation.recordDamage(player, event.getSource());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void arrow(ProjectileImpactEvent event) {
        var result = event.getImpactResult();
        if ((result == ProjectileImpactEvent.ImpactResult.DEFAULT || result == ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT)
                && event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer player
                && TenShadowsCountermeasures.interceptArrow(player, event.getProjectile())) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void attack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) TenShadowsCountermeasures.attack(player, event.getSource(), event.getAmount());
    }

    @SubscribeEvent(priority = EventPriority.MONITOR, receiveCanceled = true)
    public static void shield(ShieldBlockEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && (event.isCanceled() || event.getBlockedDamage() < event.getOriginalBlockedDamage())) {
            TenShadowsCountermeasures.bodyHit(player, event.getDamageSource());
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void push(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TenShadowsCountermeasures.push(player, event.getStrength(), event.getRatioX(), event.getRatioZ());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void breathe(LivingBreatheEvent event) { TenShadowsEnvironment.breathe(event); }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void drown(LivingDrownEvent event) { TenShadowsEnvironment.drown(event); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void applicable(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getEffectInstance().getEffect() == MobEffects.LEVITATION
                && TenShadowsStatusResponses.stopsLift(player)) event.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void equip(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.ARMOR) {
            TenShadowsCountermeasures.equipment(player);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (!(event.player instanceof ServerPlayer player)) return;
        if (event.phase == TickEvent.Phase.START) TenShadowsCountermeasures.startTick(player);
        else {
            TenShadowsAdaptation.tick(player);
            TenShadowsCountermeasures.endTick(player);
        }
    }

    private static void leave(ServerPlayer player) {
        TenShadowsAdaptation.clear(player);
        TenShadowsCountermeasures.leave(player);
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) leave(player);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) leave(player);
    }
}
