package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.TidalSurge;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectConjureWater;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectKnockback;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolTidal {
    private static final ResourceLocation LAUNCH = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "tidal_launch");
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "tidal_impact");
    private static final String AFTER_WATER = "goety_outlands:tidal_after_water";

    private SchoolTidal() {}

    private record Launch(Vec3 origin, float facing) implements IContextAttachment {
        @Override public ResourceLocation id() { return LAUNCH; }
    }

    private record Impact(HitResult hit, float facing, int lifespan) implements IContextAttachment {
        @Override public ResourceLocation id() { return IMPACT; }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberLaunch(SpellCastEvent event) {
        if (event.spell.getCastMethod() == MethodProjectile.INSTANCE && event.getEntity() instanceof ServerPlayer owner
                && GoetySchoolGlyphs.abyssBook(event.context, owner)
                && GoetySchoolGlyphs.hasAbyssPair(event.spell, EffectConjureWater.INSTANCE, EffectKnockback.INSTANCE)) {
            event.context.attachments.put(LAUNCH, new Launch(owner.position(), owner.getYRot()));
        }
    }

    static void rememberImpact(SpellContext context, HitResult hit, Vec3 incoming) {
        context.tag.remove(AFTER_WATER);
        Launch launch = context.getAttachment(LAUNCH);
        if (launch == null) return;
        // Goety waves travel horizontally. Only a truly vertical shot needs the launch facing as a tie-breaker.
        float yaw = incoming.horizontalDistanceSqr() < 1.0e-12 ? launch.facing : (float) -Math.toDegrees(Math.atan2(incoming.x, incoming.z));
        int life = (int) launch.origin.distanceTo(hit.getLocation()) + 10;
        context.attachments.put(IMPACT, new Impact(hit, yaw, life));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterWater(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectConjureWater.INSTANCE || event.context.getPreviousContext() != null) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        int index = GoetySchoolGlyphs.abyssPayload(event.spell, event.context.getCurrentIndex(), EffectKnockback.INSTANCE);
        if (index >= 0) event.context.tag.putInt(AFTER_WATER, index);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveKnockback(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectKnockback.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.abyssBook(event.context, owner)
                || !event.spellStats.hasBuff(GoetySchoolGlyphs.ABYSS) || !event.context.tag.contains(AFTER_WATER)
                || event.context.tag.getInt(AFTER_WATER) != event.context.getCurrentIndex() - 1) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        event.context.tag.remove(AFTER_WATER);
        event.setCanceled(true); // The native water and suffix keep their hit; the wave owns only its own damage and push.
        Vec3 origin = impact.hit.getLocation();
        BlockPos pos = BlockPos.containing(origin);
        if (!owner.isAlive() || owner.serverLevel() != level || !level.isInWorldBounds(pos)
                || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return;
        TidalSurge wave = new TidalSurge(level, owner);
        wave.setPos(origin);
        wave.setYRot(impact.facing);
        wave.setLifespan(impact.lifespan);
        wave.setWaveScale(Math.max(0.1F, wave.getWaveScale() + (float) event.spellStats.getAmpMultiplier() / 2));
        if (level.addFreshEntity(wave)) level.playSound(null, origin.x, origin.y, origin.z,
                SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 1, 1);
    }
}
