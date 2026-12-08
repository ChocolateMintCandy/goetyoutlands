package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.utils.SoundUtil;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSensitive;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIgnite;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolGhostFire {
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "ghost_fire_impact");

    private SchoolGhostFire() {}

    private record Impact(BlockHitResult hit) implements IContextAttachment {
        @Override public ResourceLocation id() { return IMPACT; }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void isolateImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || resolver.spell.getCastMethod() != MethodProjectile.INSTANCE || event.getHitResult().getType() == HitResult.Type.MISS
                || !GoetySchoolGlyphs.NECROMANCY.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)
                || !GoetySchoolGlyphs.hasNecromancyEffect(resolver.spell, EffectIgnite.INSTANCE, AugmentSensitive.INSTANCE)) return;
        // A later hit (even a living target that gets normal Ignite) must not overwrite an earlier pending Delay.
        shot.spellResolver = resolver.clone();
        var context = shot.spellResolver.spellContext;
        context.delay(null);
        context.attachments.remove(IMPACT);
        if (event.getHitResult() instanceof BlockHitResult hit && hit.getDirection() == Direction.UP) {
            context.attachments.put(IMPACT, new Impact(hit));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveIgnite(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectIgnite.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !(event.rayTraceResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP
                || !GoetySchoolGlyphs.NECROMANCY.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.necromancyAt(event.spell, event.context.getCurrentIndex() - 1, EffectIgnite.INSTANCE, AugmentSensitive.INSTANCE)) return;
        var method = event.spell.getCastMethod();
        if (method == MethodProjectile.INSTANCE) {
            Impact impact = event.context.getAttachment(IMPACT);
            if (impact == null || impact.hit != hit) return;
        } else if (method != MethodTouch.INSTANCE) return;

        BlockPos ground = hit.getBlockPos(), space = ground.above();
        if (!owner.isAlive() || owner.serverLevel() != level || !level.hasChunkAt(ground) || !level.isInWorldBounds(space)
                || !level.getWorldBorder().isWithinBounds(ground)) {
            event.setCanceled(true);
            return;
        }
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP) || !level.getBlockState(space).canBeReplaced()
                || !level.getFluidState(space).isEmpty()) return;

        event.setCanceled(true); // Replace only this block Ignite. The bouquet's own victims never enter the book resolver.
        Vec3 origin = hit.getLocation();
        BlockPos min = BlockPos.containing(origin.x - 1.5, origin.y, origin.z - 1.5);
        BlockPos max = BlockPos.containing(origin.x + 1.5, origin.y, origin.z + 1.5);
        if (!level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max) || !level.hasChunksAt(min, max)) return;
        int extraTicks = (int) (20.0 * EffectIgnite.INSTANCE.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier());
        WandUtil.spawn4x4IceBouquet(level, origin, owner, 0.0F, extraTicks);
        SoundUtil.playNecromancerSummon(owner);
    }
}
