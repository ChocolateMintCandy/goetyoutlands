package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.golem.IceGolem;
import com.Polarice3.Goety.common.entities.projectiles.IceChunk;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.frost.IceGolemSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectAnimate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGravity;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectInfuse;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class SchoolFrostSpells {
    private static final ResourceLocation CHUNK_IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "frost_chunk_impact");
    private static final String CHUNK_ARMED = goety_outlands.MOD_ID + ":frost_chunk_armed";
    private static final String CHILL_ARMED = goety_outlands.MOD_ID + ":frost_chill_armed";
    private static final String FROSTBORN_RECALL = goety_outlands.MOD_ID + ":frostborn_recall";
    private static final String FROSTBORN_ARMED = goety_outlands.MOD_ID + ":frostborn_armed";
    private static final String FROSTBORN_POTENCY = goety_outlands.MOD_ID + ":frostborn_potency";
    private static final EntityTypeTest<Entity, IceGolem> ICE_GOLEMS = EntityTypeTest.forClass(IceGolem.class);

    private static final Set<AbstractAugment> CHUNK_FREEZE_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);
    private static final Set<AbstractAugment> CHILL_FREEZE_ALLOWED = Set.of(
            AugmentAOE.INSTANCE, AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);
    private static final Set<AbstractAugment> ANIMATE_ALLOWED = Set.of(
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolFrostSpells() {}

    private record ChunkImpact(HitResult hit) implements IContextAttachment {
        @Override public ResourceLocation id() { return CHUNK_IMPACT; }
    }

    // --- Matchers ---

    private static int chunkFreezeAfter(Spell spell, int gravityIndex) {
        if (gravityIndex < 1 || gravityIndex >= spell.recipe.size()
                || GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.FROST) < 0
                || !EffectGravity.INSTANCE.isEnabled() || spell.recipe.get(gravityIndex) != EffectGravity.INSTANCE) return -1;
        int i = gravityIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectFreeze.INSTANCE, GoetySchoolGlyphs.FROST, CHUNK_FREEZE_ALLOWED) ? i : -1;
    }

    private static boolean isChunkFreeze(Spell spell, int freezeIndex) {
        int i = freezeIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return chunkFreezeAfter(spell, i) == freezeIndex;
    }

    private static int chillFreezeAfter(Spell spell, int infuseIndex) {
        if (infuseIndex < 1 || infuseIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectInfuse.INSTANCE.isEnabled() || spell.recipe.get(infuseIndex) != EffectInfuse.INSTANCE) return -1;
        int i = infuseIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectFreeze.INSTANCE, GoetySchoolGlyphs.FROST, CHILL_FREEZE_ALLOWED) ? i : -1;
    }

    private static boolean isChillFreeze(Spell spell, int freezeIndex) {
        int i = freezeIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return chillFreezeAfter(spell, i) == freezeIndex;
    }

    private static int animateAfterFreeze(Spell spell, int freezeIndex) {
        if (freezeIndex < 1 || freezeIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodTouch.INSTANCE || !MethodTouch.INSTANCE.isEnabled()
                || !EffectFreeze.INSTANCE.isEnabled() || spell.recipe.get(freezeIndex) != EffectFreeze.INSTANCE) return -1;
        int i = freezeIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectAnimate.INSTANCE, GoetySchoolGlyphs.FROST, ANIMATE_ALLOWED) ? i : -1;
    }

    private static boolean isFrostbornAnimate(Spell spell, int animateIndex) {
        int i = animateIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return animateAfterFreeze(spell, i) == animateIndex;
    }

    private static boolean hasFrostborn(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (animateAfterFreeze(spell, i) >= 0) return true;
        }
        return false;
    }

    // --- Event Listeners ---

    @SubscribeEvent
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && hasFrostborn(event.spell)) {
            event.context.tag.putBoolean(FROSTBORN_RECALL, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberChunkImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner) || !EffectGravity.INSTANCE.isEnabled()) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.FROST);
        if (first < 0) return;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (chunkFreezeAfter(resolver.spell, i) < 0) continue;
            HitResult hit = event.getHitResult();
            if (hit.getType() == HitResult.Type.MISS) return;
            shot.spellResolver = resolver.clone();
            var context = shot.spellResolver.spellContext;
            context.delay(null);
            context.tag.remove(CHUNK_ARMED);
            context.attachments.put(CHUNK_IMPACT, new ChunkImpact(hit));
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        var effect = event.resolveEffect;

        if (effect == EffectGravity.INSTANCE) {
            if (chunkFreezeAfter(event.spell, idx) >= 0) event.context.tag.remove(CHUNK_ARMED);
            return;
        }

        if (effect == EffectInfuse.INSTANCE) {
            int freezeIdx = chillFreezeAfter(event.spell, idx);
            if (freezeIdx < 0) return;
            event.setCanceled(true); // Never consume potions or flasks from the player's inventory.
            event.context.tag.remove(CHILL_ARMED);
            if (event.rayTraceResult instanceof EntityHitResult eh && eh.getEntity() == owner) {
                event.context.tag.putInt(CHILL_ARMED, freezeIdx);
            }
            return;
        }

        if (effect == EffectFreeze.INSTANCE) {
            int animIdx = animateAfterFreeze(event.spell, idx);
            if (animIdx >= 0) {
                event.setCanceled(true); // Keep touched blocks and targets intact before summoning the Ice Golem.
                event.context.tag.putInt(FROSTBORN_ARMED, animIdx);
                event.context.tag.putInt(FROSTBORN_POTENCY, Mth.clamp((int) Math.round(event.spellStats.getAmpMultiplier()), 0, 5));
                return;
            }
            if (isChunkFreeze(event.spell, idx)) {
                event.setCanceled(true);
                castIceChunk(level, owner, event, idx);
                return;
            }
            if (isChillFreeze(event.spell, idx)) {
                event.setCanceled(true);
                castChillHide(level, owner, event, idx);
                return;
            }
            return;
        }

        if (effect == EffectAnimate.INSTANCE && isFrostbornAnimate(event.spell, idx)) {
            event.setCanceled(true); // Never break the touched block into an Ars animated block.
            castFrostborn(level, owner, event, idx);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterGravity(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectGravity.INSTANCE || !(event.world instanceof ServerLevel)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int next = chunkFreezeAfter(event.spell, event.context.getCurrentIndex() - 1);
        if (next < 0) return;
        ChunkImpact impact = event.context.getAttachment(CHUNK_IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        event.context.tag.putInt(CHUNK_ARMED, next);
    }

    // --- Spell Implementations ---

    private static void castIceChunk(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        int armed = event.context.tag.getInt(CHUNK_ARMED);
        event.context.tag.remove(CHUNK_ARMED);
        if (armed != idx || !owner.isAlive() || owner.serverLevel() != level) return;
        ChunkImpact impact = event.context.getAttachment(CHUNK_IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        HitResult hit = impact.hit;
        IceChunk chunk;
        if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity living && living.isAlive()) {
            BlockPos base = living.blockPosition();
            if (!available(level, base)) return;
            BlockPos.MutableBlockPos pos = base.mutable();
            for (int step = 0; step < 4 && pos.getY() + 1 < level.getMaxBuildHeight(); step++) {
                if (level.getBlockState(pos.above()).blocksMotion()) break;
                pos.move(Direction.UP);
            }
            if (!level.isInWorldBounds(pos)) return;
            chunk = new IceChunk(level, owner, living);
            chunk.setPos(living.getX(), pos.getY(), living.getZ());
        } else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos struck = bh.getBlockPos();
            if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, struck)) return;
            BlockPos.MutableBlockPos pos = struck.above().mutable();
            if (!available(level, pos)) return;
            for (int step = 0; step < 3 && pos.getY() + 1 < level.getMaxBuildHeight(); step++) {
                if (level.getBlockState(pos.above()).blocksMotion()) break;
                pos.move(Direction.UP);
            }
            if (!level.isInWorldBounds(pos)) return;
            chunk = new IceChunk(level, owner, null);
            chunk.setPos(struck.getX() + 0.5, pos.getY(), struck.getZ() + 0.5);
        } else {
            return;
        }
        SpellStats stats = event.spellStats;
        float baseDamage = SpellConfig.IceChunkDamage.get().floatValue() * WandUtil.damageMultiply();
        chunk.setExtraDamage(Math.max(-baseDamage + 1.0F, (float) stats.getAmpMultiplier()));
        chunk.setStaff(false);
        chunk.hovering = Mth.clamp((int) Math.round(-20.0 * stats.getDurationMultiplier()), -40, 75);
        if (level.addFreshEntity(chunk)) {
            ModSpells.ICEOLOGY.playSound(level, owner, ModSounds.ICE_CHUNK_SUMMON.get());
        }
    }

    private static void castChillHide(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        int armed = event.context.tag.getInt(CHILL_ARMED);
        event.context.tag.remove(CHILL_ARMED);
        if (armed != idx || !(event.rayTraceResult instanceof EntityHitResult eh) || eh.getEntity() != owner
                || !owner.isAlive() || owner.serverLevel() != level) return;
        SpellStats stats = event.spellStats;
        int amplifier = Mth.clamp((int) Math.round(stats.getAmpMultiplier()), 0, 4);
        int seconds = Mth.clamp(45 + (int) Math.round(15.0 * stats.getDurationMultiplier()), 15, 180);
        int ticks = MathHelper.secondsToTicks(seconds);
        owner.addEffect(new MobEffectInstance(GoetyEffects.CHILL_HIDE.get(), ticks, amplifier));
        if (stats.getAoeMultiplier() > 0) {
            double radius = Math.min(12.0, 2.0 + 2.0 * stats.getAoeMultiplier());
            for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius))) {
                if (ally.isAlive() && ally != owner && MobUtil.areAllies(ally, owner)) {
                    ally.addEffect(new MobEffectInstance(GoetyEffects.CHILL_HIDE.get(), ticks, amplifier));
                }
            }
        }
        ModSpells.CHILLING.playSound(level, owner, ModSounds.ICE_SPIKE_HIT.get(), 1.0F, 0.5F);
    }

    private static void castFrostborn(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        int armed = event.context.tag.getInt(FROSTBORN_ARMED);
        int potency = event.context.tag.getInt(FROSTBORN_POTENCY);
        event.context.tag.remove(FROSTBORN_ARMED);
        event.context.tag.remove(FROSTBORN_POTENCY);
        if (armed != idx || !owner.isAlive() || owner.serverLevel() != level
                || !(ModSpells.FROSTBORN instanceof IceGolemSpell spell)) return;
        boolean recall = event.context.tag.getBoolean(FROSTBORN_RECALL);
        int limit = spell.summonLimit();
        List<IceGolem> owned = new ArrayList<>();
        level.getEntities(ICE_GOLEMS, g -> g.isAlive() && g.getTrueOwner() == owner
                        && (recall || !MainShadows.isAnyShadow(g)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (IceGolem golem : owned) spell.teleportServants(owner, golem);
            spell.commonResultHit(level, owner);
            return;
        }
        if (limit <= 0 || owned.size() >= limit || !EffectAnimate.INSTANCE.canSummon(owner)) return;
        double extraSeconds = EffectAnimate.INSTANCE.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier();
        int life = (int) Math.round(MobUtil.getSummonLifespan(level) + 20.0 * extraSeconds);
        if (life <= 0) return;

        IceGolem golem = ModEntityType.ICE_GOLEM.get().create(level);
        if (golem == null) return;
        if (!placeGolem(level, owner, golem, event.rayTraceResult)) return;
        golem.setTrueOwner(owner);
        golem.setPersistenceRequired();
        golem.setLimitedLife(life);
        ForgeEventFactory.onFinalizeSpawn(golem, level, level.getCurrentDifficultyAt(golem.blockPosition()),
                MobSpawnType.MOB_SUMMONED, null, null);
        spell.buffSummon(owner, golem, potency);
        spell.SummonSap(owner, golem);
        spell.setTarget(owner, golem);
        if (!level.addFreshEntity(golem)) return;
        spell.uponSummon(level, owner, ItemStack.EMPTY, golem);
        spell.summonAdvancement(owner, golem);
        summonDown(owner, spell);
        spell.playSound(level, owner, ModSounds.SUMMON_SPELL.get());
    }

    private static boolean placeGolem(ServerLevel level, ServerPlayer owner, IceGolem golem, HitResult hit) {
        BlockPos preferred = null;
        if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos p = bh.getBlockPos().relative(bh.getDirection());
            if (GoetySchoolGlyphs.mayAffectBlock(level, owner, p)) preferred = p;
        } else if (hit instanceof EntityHitResult eh) {
            BlockPos p = eh.getEntity().blockPosition();
            if (available(level, p)) preferred = p;
        }
        if (preferred != null) {
            golem.moveTo(preferred.getX() + 0.5, preferred.getY(), preferred.getZ() + 0.5, owner.getYRot(), 0.0F);
            MobUtil.moveDownToGround(golem);
            if (available(level, golem.blockPosition()) && level.noCollision(golem)) return true;
        }
        if (!BlockFinder.hasChunksAt(owner)) return false;
        BlockPos fallback = BlockFinder.SummonRadius(owner.blockPosition(), golem, level);
        if (!available(level, fallback)) return false;
        golem.moveTo(fallback.getX() + 0.5, fallback.getY(), fallback.getZ() + 0.5, owner.getYRot(), 0.0F);
        MobUtil.moveDownToGround(golem);
        return available(level, golem.blockPosition()) && level.noCollision(golem);
    }

    private static boolean available(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }

    private static void summonDown(ServerPlayer owner, IceGolemSpell spell) {
        if (!SpellConfig.SummonDown.get()) return;
        var effect = GoetyEffects.SUMMON_DOWN.get();
        var prior = owner.getEffect(effect);
        int amplifier = prior == null ? 0 : Math.min(4, prior.getAmplifier() + 1);
        if (prior != null) owner.removeEffectNoUpdate(effect);
        owner.addEffect(new MobEffectInstance(effect, spell.SummonDownDuration(), amplifier, false, false, true));
    }
}
