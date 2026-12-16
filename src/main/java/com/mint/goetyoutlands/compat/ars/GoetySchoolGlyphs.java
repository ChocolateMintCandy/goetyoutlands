package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.hollingsworth.arsnouveau.api.ArsNouveauAPI;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.item.ICasterTool;
import com.hollingsworth.arsnouveau.api.registry.GlyphRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractCastMethod;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.PlayerCaster;
import com.hollingsworth.arsnouveau.api.util.BlockUtil;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSplit;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectAnimate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectBlink;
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
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLightning;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPhantomBlock;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectPull;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRune;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSlowfall;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSnare;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonDecoy;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonUndead;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonVex;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonWolves;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWindshear;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWither;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.hollingsworth.arsnouveau.common.spell.validation.CombinedSpellValidator;
import com.hollingsworth.arsnouveau.common.spell.validation.StandardSpellValidator;
import com.mint.goetyoutlands.Register.goety_outlandsTab;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

public final class GoetySchoolGlyphs {
    static final String INSCRIBED_CAST_TAG = goety_outlands.MOD_ID + ":inscribed_focus_cast";
    static final SchoolAugment MAGIC = new SchoolAugment("none", "Magic");
    static final SchoolAugment NECROMANCY = new SchoolAugment("necromancy", "Necromancy");
    static final SchoolAugment NETHER = new SchoolAugment("nether", "Nether");
    static final SchoolAugment ILL = new SchoolAugment("ill", "Illager");
    static final SchoolAugment FROST = new SchoolAugment("frost", "Frost");
    static final SchoolAugment GEOMANCY = new SchoolAugment("geomancy", "Geomancy");
    static final SchoolAugment WIND = new SchoolAugment("wind", "Wind");
    static final SchoolAugment STORM = new SchoolAugment("storm", "Storm");
    static final SchoolAugment ABYSS = new SchoolAugment("abyss", "Abyss");
    static final SchoolAugment WILD = new SchoolAugment("wild", "Wild");
    static final SchoolAugment VOID = new SchoolAugment("void", "Void");
    private static final List<SchoolAugment> GLYPHS = List.of(MAGIC,
            NECROMANCY, NETHER,
            ILL, FROST,
            GEOMANCY, WIND,
            STORM, ABYSS,
            WILD, VOID);

    private GoetySchoolGlyphs() {}

    public static void register(IEventBus modBus) {
        DeferredRegister<Item> items = DeferredRegister.create(ForgeRegistries.ITEMS, goety_outlands.MOD_ID);
        for (SchoolAugment glyph : GLYPHS) {
            items.register(glyph.getRegistryName().getPath(), glyph::getGlyph);
        }
        items.register(modBus);
        modBus.addListener(GoetySchoolGlyphs::commonSetup);
        modBus.addListener(GoetySchoolGlyphs::addToMainTab);
    }

    private static void addToMainTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == goety_outlandsTab.ITEMS.get()) {
            for (SchoolAugment glyph : GLYPHS) event.accept(glyph.getGlyph());
        }
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        // The items are already registered. Publish the same glyph instances to Ars for books and configs.
        for (SchoolAugment glyph : GLYPHS) GlyphRegistry.registerSpell(glyph);
        event.enqueueWork(() -> {
            EffectHarm.INSTANCE.compatibleAugments.add(MAGIC);
            EffectHex.INSTANCE.compatibleAugments.add(MAGIC);
            EffectSummonDecoy.INSTANCE.compatibleAugments.add(MAGIC);
            EffectExplosion.INSTANCE.compatibleAugments.add(MAGIC);
            EffectHeal.INSTANCE.compatibleAugments.add(MAGIC);
            EffectInfuse.INSTANCE.compatibleAugments.add(MAGIC);
            EffectPhantomBlock.INSTANCE.compatibleAugments.add(MAGIC);
            EffectLinger.INSTANCE.compatibleAugments.add(MAGIC);
            EffectLinger.INSTANCE.compatibleAugments.add(FROST);
            EffectLinger.INSTANCE.compatibleAugments.add(NETHER);
            EffectSummonVex.INSTANCE.compatibleAugments.add(ILL);
            EffectFangs.INSTANCE.compatibleAugments.add(ILL);
            EffectCut.INSTANCE.compatibleAugments.add(ILL);
            EffectSummonWolves.INSTANCE.compatibleAugments.add(WILD);
            EffectSnare.INSTANCE.compatibleAugments.add(WILD);
            EffectExplosion.INSTANCE.compatibleAugments.add(ABYSS);
            EffectKnockback.INSTANCE.compatibleAugments.add(ABYSS);
            EffectSummonUndead.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectIgnite.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectHarvest.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectIntangible.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectGlide.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectFangs.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectCrush.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectExplosion.INSTANCE.compatibleAugments.add(NECROMANCY);
            EffectExplosion.INSTANCE.compatibleAugments.add(NETHER);
            EffectIgnite.INSTANCE.compatibleAugments.add(NETHER);
            EffectAnimate.INSTANCE.compatibleAugments.add(NETHER);
            EffectWither.INSTANCE.compatibleAugments.add(NETHER);
            EffectExplosion.INSTANCE.compatibleAugments.add(FROST);
            EffectFreeze.INSTANCE.compatibleAugments.add(FROST);
            EffectColdSnap.INSTANCE.compatibleAugments.add(FROST);
            EffectAnimate.INSTANCE.compatibleAugments.add(FROST);
            EffectLaunch.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectCrush.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectPhantomBlock.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectHarm.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectGravity.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectSnare.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectExplosion.INSTANCE.compatibleAugments.add(GEOMANCY);
            EffectLaunch.INSTANCE.compatibleAugments.add(WIND);
            EffectSlowfall.INSTANCE.compatibleAugments.add(WIND);
            EffectPull.INSTANCE.compatibleAugments.add(WIND);
            EffectKnockback.INSTANCE.compatibleAugments.add(WIND);
            EffectWindshear.INSTANCE.compatibleAugments.add(WIND);
            EffectInfuse.INSTANCE.compatibleAugments.add(STORM);
            EffectLightning.INSTANCE.compatibleAugments.add(STORM);
            EffectExplosion.INSTANCE.compatibleAugments.add(STORM);
            EffectBlink.INSTANCE.compatibleAugments.add(VOID);
            MinecraftForge.EVENT_BUS.register(SchoolVoidBlink.class);
            MinecraftForge.EVENT_BUS.register(SchoolBanish.class);
            MinecraftForge.EVENT_BUS.register(SchoolCharge.class);
            MinecraftForge.EVENT_BUS.register(SchoolMonsoon.class);
            MinecraftForge.EVENT_BUS.register(SchoolDischarge.class);
            MinecraftForge.EVENT_BUS.register(SchoolStormSpells.class);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, GoetySchoolGlyphs::windImpact);
            MinecraftForge.EVENT_BUS.register(SchoolWindCushion.class);
            MinecraftForge.EVENT_BUS.register(SchoolUpdraft.class);
            MinecraftForge.EVENT_BUS.register(SchoolWindSpells.class);
            MinecraftForge.EVENT_BUS.register(SchoolEarthFist.class);
            MinecraftForge.EVENT_BUS.register(SchoolPulverize.class);
            MinecraftForge.EVENT_BUS.register(SchoolGeomancySpells.class);
            MinecraftForge.EVENT_BUS.register(SchoolScatterMine.class);
            MinecraftForge.EVENT_BUS.register(SchoolFrostNova.class);
            MinecraftForge.EVENT_BUS.register(SchoolIceSpike.class);
            MinecraftForge.EVENT_BUS.register(SchoolHail.class);
            MinecraftForge.EVENT_BUS.register(SchoolFrostSpells.class);
            MinecraftForge.EVENT_BUS.register(SchoolIceStorm.class);
            MinecraftForge.EVENT_BUS.register(SchoolNetherFireBlast.class);
            MinecraftForge.EVENT_BUS.register(SchoolNetherFireball.class);
            MinecraftForge.EVENT_BUS.register(SchoolNetherProjectiles.class);
            MinecraftForge.EVENT_BUS.register(SchoolNetherSpells.class);
            MinecraftForge.EVENT_BUS.register(SchoolUndeadSummons.class);
            MinecraftForge.EVENT_BUS.register(SchoolNecromancySpells.class);
            MinecraftForge.EVENT_BUS.register(SchoolGhostFire.class);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, GoetySchoolGlyphs::abyssImpact);
            MinecraftForge.EVENT_BUS.register(SchoolBioMine.class);
            MinecraftForge.EVENT_BUS.register(SchoolTidal.class);
            MinecraftForge.EVENT_BUS.register(SchoolHunting.class);
            MinecraftForge.EVENT_BUS.register(SchoolEntangling.class);
            MinecraftForge.EVENT_BUS.register(SchoolVexing.class);
            MinecraftForge.EVENT_BUS.register(SchoolBiting.class);
            MinecraftForge.EVENT_BUS.register(SchoolIllagerFangs.class);
            MinecraftForge.EVENT_BUS.register(SchoolMagicSword.class);
            MinecraftForge.EVENT_BUS.register(SchoolProjectileBolts.class);
            MinecraftForge.EVENT_BUS.register(SchoolIllusion.class);
            MinecraftForge.EVENT_BUS.register(SchoolShockwave.class);
            MinecraftForge.EVENT_BUS.register(SchoolSoulHeal.class);
            MinecraftForge.EVENT_BUS.register(SchoolMagicSpells.class);
            MinecraftForge.EVENT_BUS.register(SchoolArrowRain.class);
            MinecraftForge.EVENT_BUS.register(SchoolFallingShowers.class);
            if (ArsNouveauAPI.getInstance().getSpellCraftingSpellValidator() instanceof StandardSpellValidator std
                    && std.combinedValidator instanceof CombinedSpellValidator combined) {
                combined.validators.add(GoetySchoolSpellValidator.INSTANCE);
            }
        });
    }

    static boolean hasWildEffect(Spell spell, AbstractEffect effect) {
        boolean afterEffect = false;
        for (var part : spell.recipe) {
            if (!(part instanceof AbstractAugment)) afterEffect = part == effect;
            else if (afterEffect && part == WILD) return true;
        }
        return false;
    }

    static boolean isAllowedCasterTool(SpellContext context) {
        if (context.tag.getBoolean(INSCRIBED_CAST_TAG)) return true;
        ItemStack stack = context.getCasterTool();
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (item instanceof ICasterTool) return true;
        return item instanceof IWand && IWand.getFocus(stack).getItem() instanceof InscribedFocus;
    }

    static boolean rootPlayerBook(SpellContext context, ServerPlayer player) {
        return context.getPreviousContext() == null && context.getCaster() instanceof PlayerCaster
                && context.getUnwrappedCaster() == player && EffectRune.INSTANCE.isRealPlayer(player)
                && isAllowedCasterTool(context);
    }

    static boolean hasSchoolAugmentAt(Spell spell, int effectIndex, SchoolAugment school) {
        if (effectIndex < 0 || effectIndex >= spell.recipe.size()) return false;
        for (int j = effectIndex + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug == school) return true;
        }
        return false;
    }

    static int frostProjectileStart(Spell spell) {
        return plainProjectileStart(spell, FROST);
    }

    // Keep piercing and sensitive terrain forms in Ars. Split and speed are already reflected in each real shot.
    static int plainProjectileStart(Spell spell, SchoolAugment school) {
        if (spell.getCastMethod() != MethodProjectile.INSTANCE || !MethodProjectile.INSTANCE.isEnabled() || !school.isEnabled()) return -1;
        int i = 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (!aug.isEnabled() || (aug != AugmentSplit.INSTANCE && aug != AugmentAccelerate.INSTANCE && aug != AugmentDecelerate.INSTANCE)) return -1;
            i++;
        }
        return i;
    }

    static boolean plainFrostFreeze(Spell spell, int index) {
        return index >= 0 && index + 1 < spell.recipe.size() && FROST.isEnabled() && EffectFreeze.INSTANCE.isEnabled()
                && spell.recipe.get(index) == EffectFreeze.INSTANCE && spell.recipe.get(index + 1) == FROST
                && (index + 2 == spell.recipe.size() || !(spell.recipe.get(index + 2) instanceof AbstractAugment));
    }

    static boolean plainGeomancyAt(Spell spell, int index, AbstractEffect effect) {
        return plainSchoolAt(spell, index, effect, GEOMANCY);
    }

    static boolean plainSchoolAt(Spell spell, int index, AbstractEffect effect, SchoolAugment school) {
        return index >= 1 && index + 1 < spell.recipe.size() && effect.isEnabled() && school.isEnabled()
                && spell.recipe.get(index) == effect && spell.recipe.get(index + 1) == school
                && (index + 2 == spell.recipe.size() || !(spell.recipe.get(index + 2) instanceof AbstractAugment));
    }

    static boolean markedSchoolAt(Spell spell, int index, AbstractEffect effect, SchoolAugment school, Set<AbstractAugment> allowed) {
        if (index < 1 || index >= spell.recipe.size() || !effect.isEnabled() || !school.isEnabled()
                || spell.recipe.get(index) != effect) return false;
        int schoolCount = 0;
        for (int j = index + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug instanceof SchoolAugment) {
                if (aug != school || ++schoolCount > 1) return false;
            } else if (!aug.isEnabled() || !allowed.contains(aug)) {
                return false;
            }
        }
        return schoolCount == 1;
    }

    static boolean singleGeomancyEffect(EffectResolveEvent.Pre event) {
        return singleSchoolEffect(event, GEOMANCY);
    }

    static boolean singleSchoolEffect(EffectResolveEvent.Pre event, SchoolAugment school) {
        var stats = event.spellStats;
        return plainSchoolAt(event.spell, event.context.getCurrentIndex() - 1, event.resolveEffect, school)
                && stats.getAugments().size() == 1 && stats.hasBuff(school) && !stats.isSensitive()
                && stats.getAoeMultiplier() == 0 && stats.getAmpMultiplier() == 0;
    }

    static boolean voidBlink(EffectResolveEvent.Pre event, ServerPlayer owner, AbstractCastMethod form) {
        if (event.resolveEffect != EffectBlink.INSTANCE || event.spell.getCastMethod() != form || !form.isEnabled()
                || !rootPlayerBook(event.context, owner) || !singleSchoolEffect(event, VOID)
                || event.spell.recipe.get(1) instanceof AbstractAugment) return false;
        // Delays and earlier blinks keep this movement phrase; Name/Sense/Rune/Invisibility do not.
        for (int i = 1; i < event.context.getCurrentIndex() - 1; ++i) {
            var part = event.spell.recipe.get(i);
            if (part != EffectDelay.INSTANCE && part != EffectBlink.INSTANCE && !(part instanceof AbstractAugment)) return false;
        }
        return true;
    }

    static boolean geomancyTouch(EffectResolveEvent.Pre event, ServerPlayer owner) {
        return event.spell.getCastMethod() == MethodTouch.INSTANCE && MethodTouch.INSTANCE.isEnabled()
                && singleGeomancyEffect(event) && !(event.spell.recipe.get(1) instanceof AbstractAugment)
                && rootPlayerBook(event.context, owner);
    }

    static boolean frostMayAffect(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        return mayAffectBlock(level, owner, pos);
    }

    static boolean mayAffectBlock(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos)
                && level.mayInteract(owner, pos) && BlockUtil.destroyRespectsClaim((Entity) owner, level, pos);
    }

    record WindImpact(HitResult hit, Vec3 origin, boolean allowedAtHit) implements IContextAttachment {
        private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "wind_impact");

        @Override public ResourceLocation id() { return ID; }

        boolean mayPlace(ServerLevel level, ServerPlayer owner) {
            return allowedAtHit && mayPlaceWind(level, owner, hit, origin);
        }
    }

    private static boolean mayPlaceWind(ServerLevel level, ServerPlayer owner, HitResult hit, Vec3 origin) {
        if (!owner.isAlive() || owner.serverLevel() != level || !owner.mayBuild()) return false;
        BlockPos anchor = BlockPos.containing(origin);
        if (!mayAffectBlock(level, owner, anchor)) return false;
        if (!(hit instanceof BlockHitResult block)) return true;
        BlockPos struck = block.getBlockPos(), face = struck.relative(block.getDirection());
        return mayAffectBlock(level, owner, struck) && (anchor.equals(face) || mayAffectBlock(level, owner, face));
    }

    @Nullable static WindImpact windHit(EffectResolveEvent event) {
        WindImpact impact = event.context.getAttachment(WindImpact.ID);
        return impact != null && impact.hit == event.rayTraceResult ? impact : null;
    }

    private static void windImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.level() instanceof ServerLevel level)
                || !(shot.getOwner() instanceof ServerPlayer owner) || !rootPlayerBook(resolver.spellContext, owner)) return;
        int first = plainProjectileStart(resolver.spell, WIND);
        if (first < 0) return;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (!SchoolWindCushion.matches(resolver.spell, i) && !SchoolUpdraft.matches(resolver.spell, i)) continue;
            HitResult hit = event.getHitResult();
            Vec3 origin;
            if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity living) origin = living.position();
            else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) origin = Vec3.atBottomCenterOf(bh.getBlockPos().above());
            else return;
            // Split shots must not share a pending Delay or replace one another's original recipient.
            shot.spellResolver = resolver.clone();
            var context = shot.spellResolver.spellContext;
            context.delay(null);
            context.attachments.put(WindImpact.ID, new WindImpact(hit, origin, mayPlaceWind(level, owner, hit, origin)));
            return;
        }
    }

    static boolean abyssBook(SpellContext context, ServerPlayer player) {
        return ABYSS.isEnabled() && rootPlayerBook(context, player);
    }

    // Check the written phrase, not a modifier supplied by equipment or attached to another effect.
    static boolean necromancyAt(Spell spell, int index, AbstractEffect effect, @Nullable AbstractAugment required) {
        if (index < 0 || index >= spell.recipe.size() || spell.recipe.get(index) != effect) return false;
        boolean marked = false, qualified = required == null;
        for (int j = index + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment augment; j++) {
            if (augment == NECROMANCY) marked = true;
            if (augment == required) qualified = true;
        }
        return marked && qualified;
    }

    static boolean hasNecromancyEffect(Spell spell, AbstractEffect effect, @Nullable AbstractAugment required) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (necromancyAt(spell, i, effect, required)) return true;
        }
        return false;
    }

    // Delay changes when the next action runs, not which action owns its augments.
    static int abyssPayload(Spell spell, int from, AbstractEffect payload) {
        for (int i = from; i < spell.recipe.size(); i++) {
            var part = spell.recipe.get(i);
            if (part instanceof AbstractAugment || part == EffectDelay.INSTANCE) continue;
            if (part == payload) {
                for (int j = i + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment; j++) {
                    if (spell.recipe.get(j) == ABYSS) return i;
                }
            }
            break;
        }
        return -1;
    }

    static boolean hasAbyssPair(Spell spell, AbstractEffect lead, AbstractEffect payload) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (spell.recipe.get(i) == lead && abyssPayload(spell, i + 1, payload) >= 0) return true;
        }
        return false;
    }

    private static void abyssImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || resolver.spell.getCastMethod() != MethodProjectile.INSTANCE || !abyssBook(resolver.spellContext, owner)
                || event.getHitResult().getType() == HitResult.Type.MISS) return;
        boolean tidal = hasAbyssPair(resolver.spell, EffectConjureWater.INSTANCE, EffectKnockback.INSTANCE);
        if (!tidal && !hasAbyssPair(resolver.spell, EffectRune.INSTANCE, EffectExplosion.INSTANCE)) return;
        // Ars shares a resolver across splits, and reuses it after piercing. Each impact owns its delay and target.
        shot.spellResolver = resolver.clone();
        var context = shot.spellResolver.spellContext;
        context.delay(null);
        if (tidal) SchoolTidal.rememberImpact(context, event.getHitResult(), shot.getDeltaMovement());
    }

    static final class SchoolAugment extends AbstractAugment {
        private SchoolAugment(String school, String name) {
            super(ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "glyph_goety_" + school), name + " School");
        }

        @Override
        protected int getDefaultManaCost() {
            return 0; // A school marker adds no surcharge; Ars still prices the complete spell.
        }
    }
}
