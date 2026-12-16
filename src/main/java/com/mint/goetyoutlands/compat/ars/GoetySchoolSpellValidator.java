package com.mint.goetyoutlands.compat.ars;

import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractCastMethod;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.ISpellValidator;
import com.hollingsworth.arsnouveau.api.spell.SpellValidationError;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectAnimate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectBlink;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectBurst;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectColdSnap;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectConjureWater;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCrush;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCut;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFangs;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGlide;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGravity;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarm;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarvest;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHeal;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHex;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIgnite;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectInfuse;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIntangible;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectKnockback;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLeap;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLightning;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPhantomBlock;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPull;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectReset;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRotate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRune;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSenseMagic;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSlowfall;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSnare;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonDecoy;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonUndead;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonVex;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonWolves;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectToss;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWindshear;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWither;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.hollingsworth.arsnouveau.common.spell.method.MethodUnderfoot;
import com.hollingsworth.arsnouveau.common.spell.validation.BaseSpellValidationError;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Hooks into Ars Nouveau's crafting validator so the Spell Book GUI natively:
 * 1) Disallows more than one Goety SchoolAugment per spell chain (resettable via EffectReset).
 * 2) Greys out SchoolAugments whose cast method + preceding effect chain has no implemented Goety linkage.
 */
final class GoetySchoolSpellValidator implements ISpellValidator {
    static final GoetySchoolSpellValidator INSTANCE = new GoetySchoolSpellValidator();

    private GoetySchoolSpellValidator() {}

    @Override
    public List<SpellValidationError> validate(List<AbstractSpellPart> spellRecipe) {
        List<SpellValidationError> errors = new ArrayList<>();
        AbstractCastMethod method = null;
        for (AbstractSpellPart part : spellRecipe) {
            if (part != null) {
                if (part instanceof AbstractCastMethod m) method = m;
                break;
            }
        }

        GoetySchoolGlyphs.SchoolAugment chainSchool = null;
        AbstractSpellPart currentAction = null;
        AbstractEffect prevEffect = null;
        AbstractEffect immediatePrevEffect = null;
        AbstractEffect effectBeforePrev = null;
        boolean hasAreaSelector = false;

        for (int pos = 0; pos < spellRecipe.size(); pos++) {
            AbstractSpellPart part = spellRecipe.get(pos);
            if (part == null) continue;

            if (part == EffectReset.INSTANCE) {
                chainSchool = null;
            }

            if (!(part instanceof AbstractAugment)) {
                if (currentAction instanceof AbstractEffect lastEffect) {
                    if (lastEffect == EffectBurst.INSTANCE || lastEffect == EffectLinger.INSTANCE) {
                        hasAreaSelector = true;
                    }
                    immediatePrevEffect = lastEffect;
                    if (lastEffect != EffectDelay.INSTANCE) {
                        effectBeforePrev = prevEffect;
                        prevEffect = lastEffect;
                    }
                }
                currentAction = part;
                continue;
            }

            if (!(part instanceof GoetySchoolGlyphs.SchoolAugment school)) continue;

            // Rule 1: Whole-chain mutual exclusion between school glyphs (until EffectReset).
            if (chainSchool != null) {
                errors.add(new BaseSpellValidationError(pos, school, "invalid_combination_policy", chainSchool, school));
                continue;
            }
            chainSchool = school;

            // Rule 2: Verify cast method + preceding effect chain matches an implemented linkage.
            if (!(currentAction instanceof AbstractEffect effect)) continue;
            boolean isFirstEffect = immediatePrevEffect == null;
            boolean leadIsFirstEffect = effectBeforePrev == null && immediatePrevEffect == prevEffect && prevEffect != null;
            if (!isValidContext(method, effect, school, prevEffect, immediatePrevEffect, isFirstEffect, leadIsFirstEffect, hasAreaSelector)) {
                errors.add(new BaseSpellValidationError(pos, school, "augment_compatibility", effect, school));
            }
        }
        return errors;
    }

    private static boolean isMethod(@Nullable AbstractCastMethod actual, AbstractCastMethod expected) {
        return actual == null || actual == expected;
    }

    private static boolean isValidContext(@Nullable AbstractCastMethod method,
                                          AbstractEffect effect,
                                          GoetySchoolGlyphs.SchoolAugment school,
                                          @Nullable AbstractEffect prevEffect,
                                          @Nullable AbstractEffect immediatePrevEffect,
                                          boolean isFirstEffect,
                                          boolean leadIsFirstEffect,
                                          boolean hasAreaSelector) {
        // --- MAGIC ---
        if (school == GoetySchoolGlyphs.MAGIC) {
            if (effect == EffectHarm.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect;
            if (effect == EffectHex.INSTANCE) {
                return (isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect) || isMethod(method, MethodSelf.INSTANCE);
            }
            if (effect == EffectSummonDecoy.INSTANCE) return true;
            if (effect == EffectHeal.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectInfuse.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectPhantomBlock.INSTANCE) {
                return isMethod(method, MethodSelf.INSTANCE) && prevEffect == EffectRotate.INSTANCE;
            }
            if (effect == EffectExplosion.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectLinger.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE);
            return false;
        }
        // --- ILLAGER ---
        if (school == GoetySchoolGlyphs.ILL) {
            if (effect == EffectSummonVex.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectCut.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectToss.INSTANCE && leadIsFirstEffect;
            }
            if (effect == EffectFangs.INSTANCE) {
                // Feast: Self -> SenseMagic -> [Delay] -> Fangs + ILL
                if (prevEffect == EffectSenseMagic.INSTANCE && isMethod(method, MethodSelf.INSTANCE)) return true;
                // Teeth: Projectile -> Gravity -> [Delay] -> Fangs + ILL
                if (prevEffect == EffectGravity.INSTANCE && isMethod(method, MethodProjectile.INSTANCE)) return true;
                // Spikes: Touch -> Snare -> [Delay] -> Fangs + ILL
                if (prevEffect == EffectSnare.INSTANCE && isMethod(method, MethodTouch.INSTANCE)) return true;
                // Biting: Self / Touch (or Burst/Linger area fangs) -> Fangs + ILL
                return hasAreaSelector || isMethod(method, MethodSelf.INSTANCE) || isMethod(method, MethodTouch.INSTANCE);
            }
            return false;
        }
        // --- NECROMANCY ---
        if (school == GoetySchoolGlyphs.NECROMANCY) {
            if (effect == EffectSummonUndead.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectIgnite.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) || isMethod(method, MethodTouch.INSTANCE);
            }
            if (effect == EffectHarvest.INSTANCE || effect == EffectIntangible.INSTANCE
                    || effect == EffectGlide.INSTANCE || effect == EffectFangs.INSTANCE
                    || effect == EffectCrush.INSTANCE || effect == EffectExplosion.INSTANCE) {
                return isMethod(method, MethodSelf.INSTANCE) && prevEffect == EffectSummonUndead.INSTANCE;
            }
            return false;
        }
        // --- NETHER ---
        if (school == GoetySchoolGlyphs.NETHER) {
            if (effect == EffectIgnite.INSTANCE) {
                // Fireball: Projectile -> Ignite + NETHER (first effect)
                if (isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect) return true;
                // Flame Strike: Projectile -> Launch -> [Delay] -> Ignite + NETHER
                if (isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectLaunch.INSTANCE) return true;
                // Blazing: Self -> Summon Vex -> [Delay] -> Ignite + NETHER
                return isMethod(method, MethodSelf.INSTANCE) && prevEffect == EffectSummonVex.INSTANCE;
            }
            if (effect == EffectExplosion.INSTANCE) {
                // Fire Blast / Ghastly / Hogging: Self -> [Summon Vex / Summon Steed] -> Explosion + NETHER
                if (isMethod(method, MethodSelf.INSTANCE)) return true;
                // Lavaball: Projectile -> Explosion + NETHER (first effect)
                return isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect;
            }
            if (effect == EffectAnimate.INSTANCE) {
                // Magma Bomb: Projectile -> Explosion -> Animate + NETHER (Explosion is first effect)
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectExplosion.INSTANCE && leadIsFirstEffect;
            }
            if (effect == EffectWither.INSTANCE) {
                // Wither Skull: Projectile -> Wither + NETHER (first effect)
                return isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect;
            }
            if (effect == EffectLinger.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE);
            return false;
        }
        // --- FROST ---
        if (school == GoetySchoolGlyphs.FROST) {
            if (effect == EffectExplosion.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectLinger.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE);
            if (effect == EffectColdSnap.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectIntangible.INSTANCE && leadIsFirstEffect;
            }
            if (effect == EffectAnimate.INSTANCE) {
                return isMethod(method, MethodTouch.INSTANCE) && prevEffect == EffectFreeze.INSTANCE;
            }
            if (effect == EffectFreeze.INSTANCE) {
                // Ice Spike: Projectile -> Freeze + FROST (first effect)
                if (isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect) return true;
                // Hail: Projectile -> ConjureWater -> [Delay] -> Freeze + FROST
                if (isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectConjureWater.INSTANCE) return true;
                // Ice Chunk: Projectile -> Gravity -> [Delay] -> Freeze + FROST
                if (isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectGravity.INSTANCE) return true;
                // Chill Hide: Self -> Infuse -> [Delay] -> Freeze + FROST
                return isMethod(method, MethodSelf.INSTANCE) && prevEffect == EffectInfuse.INSTANCE;
            }
            return false;
        }
        // --- GEOMANCY ---
        if (school == GoetySchoolGlyphs.GEOMANCY) {
            if (effect == EffectLaunch.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE);
            if (effect == EffectCrush.INSTANCE) return isMethod(method, MethodTouch.INSTANCE);
            if (effect == EffectPhantomBlock.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE);
            if (effect == EffectHarm.INSTANCE) {
                return isMethod(method, MethodUnderfoot.INSTANCE) && prevEffect == EffectLaunch.INSTANCE;
            }
            if (effect == EffectGravity.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectToss.INSTANCE && leadIsFirstEffect;
            }
            if (effect == EffectSnare.INSTANCE) {
                return isMethod(method, MethodSelf.INSTANCE) && prevEffect == EffectKnockback.INSTANCE;
            }
            if (effect == EffectExplosion.INSTANCE) {
                // Scatter Mine: Touch / Projectile -> Rune -> [Delay] -> Explosion + GEOMANCY
                if ((isMethod(method, MethodTouch.INSTANCE) || isMethod(method, MethodProjectile.INSTANCE))
                        && prevEffect == EffectRune.INSTANCE) return true;
                // Eruption: Projectile -> Launch -> [Delay] -> Explosion + GEOMANCY
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectLaunch.INSTANCE;
            }
            return false;
        }
        // --- WIND ---
        if (school == GoetySchoolGlyphs.WIND) {
            if (effect == EffectSlowfall.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE);
            if (effect == EffectLaunch.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) && immediatePrevEffect == EffectDelay.INSTANCE;
            }
            if (effect == EffectPull.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectRotate.INSTANCE && leadIsFirstEffect;
            }
            if (effect == EffectWindshear.INSTANCE) return isMethod(method, MethodProjectile.INSTANCE) && isFirstEffect;
            if (effect == EffectKnockback.INSTANCE) {
                return isMethod(method, MethodTouch.INSTANCE) || isMethod(method, MethodSelf.INSTANCE);
            }
            return false;
        }
        // --- STORM ---
        if (school == GoetySchoolGlyphs.STORM) {
            if (effect == EffectInfuse.INSTANCE) return isMethod(method, MethodTouch.INSTANCE);
            if (effect == EffectLightning.INSTANCE) {
                // Monsoon / Thunderbolt / Electrocute / Thunderstorm
                if (isMethod(method, MethodProjectile.INSTANCE)) {
                    if (prevEffect == EffectConjureWater.INSTANCE || prevEffect == EffectHarm.INSTANCE) return true;
                    if (prevEffect == EffectSenseMagic.INSTANCE && leadIsFirstEffect) return true;
                    if (immediatePrevEffect == EffectLinger.INSTANCE) return true;
                }
                // Sprightly / Bolting
                if (isMethod(method, MethodSelf.INSTANCE)) {
                    return prevEffect == EffectSummonVex.INSTANCE || prevEffect == EffectLeap.INSTANCE;
                }
                return false;
            }
            if (effect == EffectExplosion.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            return false;
        }
        // --- ABYSS ---
        if (school == GoetySchoolGlyphs.ABYSS) {
            if (effect == EffectExplosion.INSTANCE) {
                return (isMethod(method, MethodTouch.INSTANCE) || isMethod(method, MethodProjectile.INSTANCE))
                        && prevEffect == EffectRune.INSTANCE;
            }
            if (effect == EffectKnockback.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) && prevEffect == EffectConjureWater.INSTANCE;
            }
            return false;
        }
        // --- WILD ---
        if (school == GoetySchoolGlyphs.WILD) {
            if (effect == EffectSummonWolves.INSTANCE) return isMethod(method, MethodSelf.INSTANCE);
            if (effect == EffectSnare.INSTANCE) {
                return isMethod(method, MethodProjectile.INSTANCE) || isMethod(method, MethodTouch.INSTANCE);
            }
            return false;
        }
        // --- VOID ---
        if (school == GoetySchoolGlyphs.VOID) {
            if (effect == EffectBlink.INSTANCE) {
                return isMethod(method, MethodSelf.INSTANCE) || isMethod(method, MethodTouch.INSTANCE);
            }
            return false;
        }
        return false;
    }
}
