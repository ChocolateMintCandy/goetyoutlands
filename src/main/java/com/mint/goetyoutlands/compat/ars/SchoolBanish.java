package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModTags;
import com.Polarice3.Goety.utils.MobUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.common.items.WarpScroll;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolBanish {
    private SchoolBanish() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveBlink(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target)
                || target == owner || !GoetySchoolGlyphs.voidBlink(event, owner, MethodTouch.INSTANCE)) return;
        // Ars owns a recorded scroll, including its wrong-dimension no-op and stable cross-dimension transfer.
        var offhand = owner.getOffhandItem();
        if (offhand.hasTag() && WarpScroll.WarpScrollData.get(offhand).isValid()) return;
        event.setCanceled(true);
        if (!owner.isAlive() || owner.serverLevel() != level || !target.isAlive() || target.level() != level
                || target.getMaxHealth() > SpellConfig.BanishMaxHealth.get() || target.getType().is(ModTags.EntityTypes.BANISH_IMMUNE)
                || MobUtil.hasEntityTypesConfig(SpellConfig.BanishBlackList.get(), target.getType())) return;
        // Goety's event at the caster is a veto, not a request to send the victim to the caster's feet.
        if (ForgeEventFactory.onEnderTeleport(target, owner.getX(), owner.getY(), owner.getZ()).isCanceled()
                || !target.isAlive() || target.level() != level || !owner.isAlive() || owner.serverLevel() != level) return;

        // BanishSpell.touchResult reads the caster's equipped focus. Use its unmodified range for books instead.
        int range = ModSpells.BANISH.defaultStats().getRange();
        var random = target.getRandom();
        var from = target.position();
        for (int i = 0; i < range; ++i) {
            Vec3 probe = new Vec3(from.x + (random.nextDouble() - 0.5) * range,
                    Mth.clamp(from.y + random.nextInt(range) - range / 2, level.getMinBuildHeight(),
                            level.getMinBuildHeight() + level.getLogicalHeight() - 1), from.z + (random.nextDouble() - 0.5) * range);
            if (owner.distanceToSqr(probe) <= range / 4.0) continue;
            Vec3 dest = SchoolVoidBlink.groundBelow(level, target, probe, level.getHeight());
            if (dest == null) continue;
            SchoolVoidBlink.moveOnly(level, target, dest);
            var sound = target instanceof Fox ? SoundEvents.FOX_TELEPORT : SoundEvents.CHORUS_FRUIT_TELEPORT;
            level.playSound(null, from.x, from.y, from.z, sound, SoundSource.PLAYERS, 1, 1);
            target.playSound(sound, 1, 1);
            return;
        }
    }
}
