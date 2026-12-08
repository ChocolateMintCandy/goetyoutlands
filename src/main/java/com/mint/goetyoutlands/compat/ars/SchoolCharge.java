package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.magic.ITouchSpell;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectInfuse;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolCharge {
    private SchoolCharge() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveInfuse(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectInfuse.INSTANCE || event.spell.getCastMethod() != MethodTouch.INSTANCE
                || !MethodTouch.INSTANCE.isEnabled() || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !GoetySchoolGlyphs.singleSchoolEffect(event, GoetySchoolGlyphs.STORM)
                || event.spell.recipe.get(1) instanceof AbstractAugment
                || !(event.rayTraceResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target)
                || !(ModSpells.CHARGE instanceof ITouchSpell charge)) return;

        event.setCanceled(true); // Replaces this Infuse, including its potion/flask extraction.
        if (!owner.isAlive() || owner.serverLevel() != level || !target.isAlive() || target.level() != level) return;
        var base = charge.defaultStats();
        // Charge lives on the target. No wand, storm-staff chain or second payment belongs to the book.
        if (charge.targetConditions(level, owner, target, ItemStack.EMPTY, base))
            charge.touchResult(level, owner, target, ItemStack.EMPTY, base);
    }
}
