package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.EarthFist;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.init.ModSounds;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolEarthFist {
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "earth_fist_impact");

    private SchoolEarthFist() {}

    private record Impact(HitResult hit, Vec3 origin, float yaw) implements IContextAttachment {
        @Override public ResourceLocation id() { return IMPACT; }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.GEOMANCY);
        if (first < 0) return;
        HitResult hit = event.getHitResult();
        Vec3 point = hit.getLocation();
        if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity target) {
            point = new Vec3(point.x, target.getY(), point.z);
        } else if (!(hit instanceof BlockHitResult) || hit.getType() != HitResult.Type.BLOCK) return;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (!GoetySchoolGlyphs.plainGeomancyAt(resolver.spell, i, EffectLaunch.INSTANCE)) continue;
            // Split projectiles share a resolver. Isolate it before Ars queues even the first Delay.
            shot.spellResolver = resolver.clone();
            var context = shot.spellResolver.spellContext;
            context.delay(null);
            Vec3 v = shot.getDeltaMovement();
            float yaw = (float) Math.toDegrees(Mth.atan2(v.z, v.x));
            context.attachments.put(IMPACT, new Impact(hit, point, yaw));
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveLaunch(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectLaunch.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.singleGeomancyEffect(event)) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        event.setCanceled(true); // The fist selects its own victims; the resolver keeps the projectile's original hit.
        BlockPos pos = BlockPos.containing(impact.origin);
        if (!owner.isAlive() || owner.serverLevel() != level || !level.isInWorldBounds(pos)
                || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return;
        if (impact.hit instanceof BlockHitResult block && (!GoetySchoolGlyphs.mayAffectBlock(level, owner, block.getBlockPos())
                || !GoetySchoolGlyphs.mayAffectBlock(level, owner, block.getBlockPos().relative(block.getDirection())))) return;
        EarthFist fist = new EarthFist(level, impact.origin, owner);
        fist.setYRot(impact.yaw);
        fist.setWarmupDelayTicks(10);
        if (level.addFreshEntity(fist)) ModSpells.EARTH_PUNCH.playSound(level, fist, ModSounds.RUMBLE.get());
    }
}
