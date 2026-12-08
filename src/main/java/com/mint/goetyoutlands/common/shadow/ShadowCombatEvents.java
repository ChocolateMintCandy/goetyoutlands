package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.utils.MobUtil;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class ShadowCombatEvents {
    private ShadowCombatEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void scaleShadowHit(LivingDamageEvent event) {
        if (!event.getEntity().level().isClientSide && event.getAmount() > 0
                && ShadowStrength.isReduced(attacker(event.getSource()))) {
            event.setAmount(event.getAmount() * ShadowStrength.FRACTION);
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        float damage = event.getAmount();
        if (victim.level().isClientSide || !victim.isAlive() || !(damage > 0) || !Float.isFinite(damage)) return;
        LivingEntity attacker = attacker(event.getSource());
        if (attacker == null || attacker == victim || attacker.level() != victim.level()) return;

        ServerPlayer outgoing = attacker instanceof ServerPlayer p && ShadowBinding.available(p) ? p : null;
        ServerPlayer incoming = victim instanceof ServerPlayer p && ShadowBinding.available(p) ? p : null;
        if (outgoing == null && incoming == null) return;
        if (MobUtil.areAllies(attacker, victim)) return;
        if (attacker instanceof Player p && victim instanceof Player other && !p.canHarmPlayer(other)) return;
        if (outgoing != null && isEnemy(outgoing, victim)) ShadowCombatState.recordHit(outgoing);
        if (incoming != null) ShadowCombatState.recordHit(incoming);
    }

    @Nullable
    private static LivingEntity attacker(DamageSource source) {
        Entity direct = source.getDirectEntity();
        // Stop at the actual fighter/caster. A servant's damage must not count as its master's hit.
        if (direct instanceof LivingEntity fighter) return fighter;
        if (direct instanceof TraceableEntity shot && shot.getOwner() instanceof LivingEntity shooter) return shooter;
        if (direct instanceof IOwned spell) {
            LivingEntity caster = spell.getTrueOwner();
            if (caster != null) return caster;
        }
        return source.getEntity() instanceof LivingEntity credited ? credited : null;
    }

    private static boolean isEnemy(ServerPlayer player, LivingEntity other) {
        return other instanceof Player || other instanceof Enemy || other.getType().getCategory() == MobCategory.MONSTER
                || (other instanceof Mob mob && mob.getTarget() == player)
                || (other instanceof NeutralMob neutral && neutral.isAngryAt(player));
    }

    @SubscribeEvent
    public static void afterPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            ShadowCombatState.tick(player);
            MainShadows.tick(player);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ShadowCombatState.leaveCombat(player);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MainShadows.clear(player);
            ShadowCombatState.leaveCombat(player);
        }
    }
}
