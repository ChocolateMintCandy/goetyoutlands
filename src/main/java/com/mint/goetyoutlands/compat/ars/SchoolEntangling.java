package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.EntangleVines;
import com.Polarice3.Goety.utils.CuriosFinder;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSplit;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSnare;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolEntangling {
    private SchoolEntangling() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void isolateImpact(SpellProjectileHitEvent event) {
        EntityProjectileSpell shot = event.getProjectile();
        SpellResolver resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || resolver.spell.getCastMethod() != MethodProjectile.INSTANCE || !EffectSnare.INSTANCE.isRealPlayer(owner)
                || !(resolver.spellContext.getCasterTool().getItem() instanceof SpellBook) || !GoetySchoolGlyphs.WILD.isEnabled()
                || !EffectSnare.INSTANCE.isEnabled() || !GoetySchoolGlyphs.hasWildEffect(resolver.spell, EffectSnare.INSTANCE)) return;
        if (resolver.spell.getBuffsAtIndex(0, owner, AugmentSplit.INSTANCE) == 0
                && resolver.spell.getBuffsAtIndex(0, owner, AugmentPierce.INSTANCE) == 0) return;
        // Split and piercing impacts must not overwrite another impact's pending Delay or its original target.
        shot.spellResolver = resolver.clone();
        shot.spellResolver.spellContext.delay(null);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveSnare(EffectResolveEvent.Pre event) {
        EffectSnare snare = EffectSnare.INSTANCE;
        if (event.resolveEffect != snare || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !snare.isRealPlayer(owner)
                || !(event.context.getCasterTool().getItem() instanceof SpellBook) || !GoetySchoolGlyphs.WILD.isEnabled()
                || !event.spellStats.hasBuff(GoetySchoolGlyphs.WILD) || !(event.rayTraceResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) return;
        var method = event.spell.getCastMethod();
        if (method != MethodTouch.INSTANCE && method != MethodProjectile.INSTANCE) return;

        event.setCanceled(true); // Never snare instantly, and never replace the resolver's hit with the vine's eventual captive.
        if (!owner.isAlive() || owner.serverLevel() != level || !target.isAlive() || target.level() != level) return;
        Vec3 impact = hit.getLocation();
        BlockPos pos = BlockPos.containing(impact);
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return;
        EntangleVines roots = new EntangleVines(level, owner, pos);
        roots.setPos(impact); // Preserve the precise hit even if a Delay precedes this segment. Goety grounds it and selects the captive.
        roots.setLifeSpan((int) (roots.getLifeSpan() + 20.0 * snare.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier()));
        roots.setDamaging(CuriosFinder.hasWildRobe(owner));
        level.addFreshEntity(roots);
    }
}
