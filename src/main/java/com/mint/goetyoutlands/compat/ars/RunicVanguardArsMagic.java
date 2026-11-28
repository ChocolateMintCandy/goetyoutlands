package com.mint.goetyoutlands.compat.ars;

import com.hollingsworth.arsnouveau.api.spell.EntitySpellResolver;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.LivingCaster;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIgnite;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPull;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSnare;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.hollingsworth.arsnouveau.setup.registry.ModPotions;
import com.mint.goetyoutlands.common.entity.RunicVanguardServant;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

public final class RunicVanguardArsMagic {
    private RunicVanguardArsMagic() { }

    public static void onThrust(ServerLevel level, RunicVanguardServant caster, LivingEntity target) {
        Spell spell = switch (caster.getAttunement()) {
            case "water" -> new Spell(MethodTouch.INSTANCE, EffectFreeze.INSTANCE);
            case "fire" -> new Spell(MethodTouch.INSTANCE, EffectIgnite.INSTANCE);
            case "earth" -> target.hasEffect(ModPotions.SNARE_EFFECT.get()) ? null : new Spell(MethodTouch.INSTANCE, EffectSnare.INSTANCE);
            case "air" -> new Spell(MethodTouch.INSTANCE, EffectPull.INSTANCE, AugmentDampen.INSTANCE);
            default -> null;
        };
        if (spell == null) return;
        SpellContext context = new SpellContext(level, spell, caster, new LivingCaster(caster));
        new EntitySpellResolver(context).onCastOnEntity(target);
    }
}
