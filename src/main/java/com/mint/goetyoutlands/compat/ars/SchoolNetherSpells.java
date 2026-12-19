package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.GhastServant;
import com.Polarice3.Goety.common.entities.ally.MiniGhast;
import com.Polarice3.Goety.common.entities.hostile.servants.Inferno;
import com.Polarice3.Goety.common.entities.hostile.servants.Malghast;
import com.Polarice3.Goety.common.entities.neutral.BlazeServant;
import com.Polarice3.Goety.common.entities.neutral.BurningHoglin;
import com.Polarice3.Goety.common.entities.util.FirePillar;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.common.magic.spells.nether.BlazeSpell;
import com.Polarice3.Goety.common.magic.spells.nether.GhastSpell;
import com.Polarice3.Goety.common.magic.spells.nether.HoggingSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.CuriosFinder;
import com.Polarice3.Goety.utils.EffectsUtil;
import com.Polarice3.Goety.utils.MobUtil;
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
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSensitive;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIgnite;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLaunch;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonSteed;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonVex;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Nether-school area & summon linkages:
 * - Flame Strike: Projectile -> Launch -> [Delay] -> Ignite + NETHER
 * - Ghastly:      Self -> Summon Vex -> [Delay] -> Explosion + NETHER
 * - Blazing:      Self -> Summon Vex -> [Delay] -> Ignite + NETHER
 * - Hogging:      Self -> Summon Steed -> [Delay] -> Explosion + NETHER
 */
public final class SchoolNetherSpells {
    private static final ResourceLocation FLAME_IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "nether_flame_strike_impact");
    private static final ResourceLocation FLAME_PARAMS = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "nether_flame_strike_params");
    private static final ResourceLocation SUMMON_LEAD = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "nether_summon_lead");
    private static final String RECALL = goety_outlands.MOD_ID + ":nether_summon_recall";

    private static final EntityTypeTest<Entity, Malghast> GHASTS = EntityTypeTest.forClass(Malghast.class);
    private static final EntityTypeTest<Entity, BlazeServant> BLAZES = EntityTypeTest.forClass(BlazeServant.class);
    private static final EntityTypeTest<Entity, BurningHoglin> HOGLINS = EntityTypeTest.forClass(BurningHoglin.class);

    private static final Set<AbstractAugment> EXPLOSION_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE, AugmentAOE.INSTANCE);
    private static final Set<AbstractAugment> IGNITE_ALLOWED = Set.of(
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE,
            AugmentAOE.INSTANCE, AugmentPierce.INSTANCE, AugmentSensitive.INSTANCE);

    private SchoolNetherSpells() {}

    private enum SummonKind { GHAST, BLAZE, HOGGING }

    private record FlameImpact(HitResult hit) implements IContextAttachment {
        @Override public ResourceLocation id() { return FLAME_IMPACT; }
    }

    private record FlameParams(int igniteIndex, double amp, double aoe) implements IContextAttachment {
        @Override public ResourceLocation id() { return FLAME_PARAMS; }
    }

    private record SummonLead(int markerIndex, SummonKind kind, double duration, double aoe) implements IContextAttachment {
        @Override public ResourceLocation id() { return SUMMON_LEAD; }
    }

    // --- Matchers ---

    static boolean claims(EffectResolveEvent.Pre event) {
        return event.context.getPreviousContext() == null
                && summonExplosionKind(event.spell, event.context.getCurrentIndex() - 1) != null;
    }

    private static int flameIgniteAfter(Spell spell, int launchIndex) {
        if (launchIndex < 1 || launchIndex >= spell.recipe.size()
                || GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.NETHER) < 0
                || !EffectLaunch.INSTANCE.isEnabled() || spell.recipe.get(launchIndex) != EffectLaunch.INSTANCE) return -1;
        int i = launchIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectIgnite.INSTANCE, GoetySchoolGlyphs.NETHER, IGNITE_ALLOWED) ? i : -1;
    }

    private static boolean isFlameStrikeIgnite(Spell spell, int igniteIndex) {
        int i = igniteIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return flameIgniteAfter(spell, i) == igniteIndex;
    }

    private static int markerAfterVex(Spell spell, int vexIndex) {
        if (vexIndex < 1 || vexIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectSummonVex.INSTANCE.isEnabled() || spell.recipe.get(vexIndex) != EffectSummonVex.INSTANCE) return -1;
        int i = vexIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        if (GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectExplosion.INSTANCE, GoetySchoolGlyphs.NETHER, EXPLOSION_ALLOWED)
                || GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectIgnite.INSTANCE, GoetySchoolGlyphs.NETHER, IGNITE_ALLOWED)) {
            return i;
        }
        return -1;
    }

    private static int explosionAfterSteed(Spell spell, int steedIndex) {
        if (steedIndex < 1 || steedIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectSummonSteed.INSTANCE.isEnabled() || spell.recipe.get(steedIndex) != EffectSummonSteed.INSTANCE) return -1;
        int i = steedIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectExplosion.INSTANCE, GoetySchoolGlyphs.NETHER, EXPLOSION_ALLOWED) ? i : -1;
    }

    @Nullable
    private static SummonKind summonExplosionKind(Spell spell, int explosionIndex) {
        int i = explosionIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        if (markerAfterVex(spell, i) == explosionIndex) return SummonKind.GHAST;
        if (explosionAfterSteed(spell, i) == explosionIndex) return SummonKind.HOGGING;
        return null;
    }

    private static boolean isBlazeIgnite(Spell spell, int igniteIndex) {
        int i = igniteIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        return markerAfterVex(spell, i) == igniteIndex;
    }

    private static boolean hasRecallableSummon(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (markerAfterVex(spell, i) >= 0) return true;
        }
        return false;
    }

    // --- Event Listeners ---

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.NETHER.isEnabled()
                && GoetySchoolGlyphs.rootPlayerBook(event.context, owner) && hasRecallableSummon(event.spell)) {
            event.context.tag.putBoolean(RECALL, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberFlameImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner) || !EffectLaunch.INSTANCE.isEnabled()) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.NETHER);
        if (first < 0) return;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (flameIgniteAfter(resolver.spell, i) < 0) continue;
            HitResult hit = event.getHitResult();
            if (hit.getType() == HitResult.Type.MISS) return;
            shot.spellResolver = resolver.clone();
            var context = shot.spellResolver.spellContext;
            context.delay(null);
            context.attachments.remove(FLAME_PARAMS);
            context.attachments.put(FLAME_IMPACT, new FlameImpact(hit));
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.NETHER.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        var effect = event.resolveEffect;

        if (effect == EffectLaunch.INSTANCE) {
            int igniteIdx = flameIgniteAfter(event.spell, idx);
            if (igniteIdx < 0) return;
            event.setCanceled(true); // Never launch entities/blocks for a Flame Strike phrase.
            event.context.attachments.put(FLAME_PARAMS, new FlameParams(
                    igniteIdx, event.spellStats.getAmpMultiplier(), event.spellStats.getAoeMultiplier()));
            return;
        }

        if (effect == EffectSummonVex.INSTANCE) {
            int markerIdx = markerAfterVex(event.spell, idx);
            if (markerIdx < 0) return;
            event.setCanceled(true); // Never spawn Ars vexes or apply Ars summoning sickness.
            SummonKind kind = event.spell.recipe.get(markerIdx) == EffectExplosion.INSTANCE ? SummonKind.GHAST : SummonKind.BLAZE;
            event.context.attachments.put(SUMMON_LEAD, new SummonLead(
                    markerIdx, kind, event.spellStats.getDurationMultiplier(), 0.0D));
            return;
        }

        if (effect == EffectSummonSteed.INSTANCE) {
            int markerIdx = explosionAfterSteed(event.spell, idx);
            if (markerIdx < 0) return;
            event.setCanceled(true); // Never spawn Ars horses or apply Ars summoning sickness.
            event.context.attachments.put(SUMMON_LEAD, new SummonLead(
                    markerIdx, SummonKind.HOGGING, event.spellStats.getDurationMultiplier(), event.spellStats.getAoeMultiplier()));
            return;
        }

        if (effect == EffectIgnite.INSTANCE) {
            if (isFlameStrikeIgnite(event.spell, idx)) {
                event.setCanceled(true); // Never place plain fire for Flame Strike.
                castFlameStrike(level, owner, event, idx);
                return;
            }
            if (isBlazeIgnite(event.spell, idx)) {
                event.setCanceled(true); // Never ignite the caster for Blazing.
                castBlaze(level, owner, event, idx);
            }
            return;
        }

        if (effect == EffectExplosion.INSTANCE) {
            SummonKind kind = summonExplosionKind(event.spell, idx);
            if (kind == null) return;
            event.setCanceled(true); // Never explode the caster for Ghastly / Hogging.
            if (kind == SummonKind.GHAST) castGhast(level, owner, event, idx);
            else castHogging(level, owner, event, idx);
        }
    }

    // --- Spell Implementations ---

    private static void castFlameStrike(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        FlameParams params = event.context.getAttachment(FLAME_PARAMS);
        event.context.attachments.remove(FLAME_PARAMS);
        FlameImpact impact = event.context.getAttachment(FLAME_IMPACT);
        if (params == null || params.igniteIndex != idx || impact == null || impact.hit != event.rayTraceResult
                || !owner.isAlive() || owner.serverLevel() != level) return;

        SpellStat base = ModSpells.FLAME_STRIKE.defaultStats();
        Vec3 center = impact.hit instanceof EntityHitResult eh ? eh.getEntity().position() : impact.hit.getLocation();
        double radius = Mth.clamp(base.getRadius() + params.aoe + event.spellStats.getAoeMultiplier(), 1.5D, 8.0D);
        int duration = Math.max(40, (int) Math.round(base.getDuration()
                + 20.0 * EffectIgnite.INSTANCE.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier()));
        int warmUp = Math.max(10, ModSpells.FLAME_STRIKE.defaultCastDuration() - 10);
        float extraDamage = (float) params.amp;

        boolean spawned = false;
        for (Vec3 pos : BlockFinder.buildOuterBlockCircle(center, radius)) {
            BlockPos bp = BlockPos.containing(pos);
            if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, bp)) continue;
            FirePillar flames = new FirePillar(level, pos.x, pos.y, pos.z);
            flames.setOwner(owner);
            flames.setDuration(duration);
            flames.setWarmUp(warmUp);
            flames.setExtraDamage(extraDamage);
            MobUtil.moveDownToGround(flames);
            if (available(level, flames.blockPosition()) && level.addFreshEntity(flames)) {
                spawned = true;
            }
        }
        if (spawned) ModSpells.FLAME_STRIKE.playSound(level, owner, ModSounds.RUMBLE.get());
    }

    private static void castGhast(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        SummonLead lead = event.context.getAttachment(SUMMON_LEAD);
        event.context.attachments.remove(SUMMON_LEAD);
        if (lead == null || lead.kind != SummonKind.GHAST || lead.markerIndex != idx
                || !owner.isAlive() || owner.serverLevel() != level
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !(ModSpells.GHASTLY instanceof GhastSpell spell)) return;

        boolean recall = event.context.tag.getBoolean(RECALL);
        int limit = spell.summonLimit();
        List<Malghast> owned = new ArrayList<>();
        level.getEntities(GHASTS, m -> m.isAlive() && m.getTrueOwner() == owner
                        && (recall || !MainShadows.isAnyShadow(m)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (Malghast mob : owned) spell.teleportServants(owner, mob);
            spell.commonResultHit(level, owner);
            return;
        }
        if (limit <= 0 || !EffectSummonVex.INSTANCE.canSummon(owner) || !BlockFinder.hasChunksAt(owner)) return;

        int life = MobUtil.getSummonLifespan(level) + (int) Math.round(20.0 * EffectSummonVex.INSTANCE.EXTEND_TIME.get() * lead.duration);
        if (life <= 0) return;

        boolean netherPower = spell.NetherPower(owner);
        int desired = netherPower ? 1 : 3;
        int count = Math.min(desired, limit - owned.size());
        if (count <= 0) return;

        SpellStats stats = event.spellStats;
        int potency = Math.max(0, (int) Math.round(stats.getAmpMultiplier()));
        float extraBlast = Mth.clamp(potency, 0, SpellConfig.MaxRadiusLevel.get()) / 2.5F
                + (float) Math.max(0.0D, stats.getAoeMultiplier() * 0.5D);
        int fireDamage = Mth.clamp(potency, 0, 10) - EffectsUtil.getAmplifierPlus(owner, MobEffects.WEAKNESS);

        boolean joined = false;
        for (int i = 0; i < count; i++) {
            BlockPos pos = owner.blockPosition().offset(-2 + owner.getRandom().nextInt(5), 1, -2 + owner.getRandom().nextInt(5));
            Malghast ghast;
            if (netherPower) {
                ghast = CuriosFinder.hasUnholySet(owner)
                        ? new Malghast(ModEntityType.MALGHAST.get(), level)
                        : new GhastServant(ModEntityType.GHAST_SERVANT.get(), level);
                pos = BlockFinder.SummonFlyingRadius(owner.blockPosition().above(2), ghast, level, 12);
            } else {
                ghast = new MiniGhast(ModEntityType.MINI_GHAST.get(), level);
            }
            if (!available(level, pos)) continue;
            ghast.setTrueOwner(owner);
            ghast.moveTo(pos, owner.getYRot(), 0.0F);
            ForgeEventFactory.onFinalizeSpawn(ghast, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
            ghast.setLimitedLife(life);
            spell.SummonSap(owner, ghast);
            ghast.setFireBallDamage(fireDamage);
            ghast.setExplosionPower(ghast.getExplosionPower() + extraBlast);
            spell.setTarget(owner, ghast);
            if (level.addFreshEntity(ghast)) {
                spell.uponSummon(level, owner, ItemStack.EMPTY, ghast);
                spell.summonAdvancement(owner, ghast);
                joined = true;
            }
        }
        if (joined) {
            summonDown(owner, spell);
            spell.playSound(level, owner, ModSounds.SUMMON_SPELL.get());
        }
    }

    private static void castBlaze(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        SummonLead lead = event.context.getAttachment(SUMMON_LEAD);
        event.context.attachments.remove(SUMMON_LEAD);
        if (lead == null || lead.kind != SummonKind.BLAZE || lead.markerIndex != idx
                || !owner.isAlive() || owner.serverLevel() != level
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !(ModSpells.BLAZING instanceof BlazeSpell spell)) return;

        boolean recall = event.context.tag.getBoolean(RECALL);
        int limit = spell.summonLimit();
        List<BlazeServant> owned = new ArrayList<>();
        level.getEntities(BLAZES, m -> m.isAlive() && m.getTrueOwner() == owner
                        && (recall || !MainShadows.isAnyShadow(m)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (BlazeServant mob : owned) spell.teleportServants(owner, mob);
            spell.commonResultHit(level, owner);
            return;
        }
        if (limit <= 0 || owned.size() >= limit || !EffectSummonVex.INSTANCE.canSummon(owner) || !BlockFinder.hasChunksAt(owner)) return;

        int extraTicks = (int) Math.round(20.0 * (EffectSummonVex.INSTANCE.EXTEND_TIME.get() * lead.duration
                + EffectIgnite.INSTANCE.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier()));
        int life = MobUtil.getSummonLifespan(level) + extraTicks;
        if (life <= 0) return;

        BlazeServant blaze = CuriosFinder.hasUnholySet(owner)
                ? new Inferno(ModEntityType.INFERNO.get(), level)
                : new BlazeServant(ModEntityType.BLAZE_SERVANT.get(), level);
        BlockPos pos = owner.isUnderWater()
                ? BlockFinder.SummonWaterRadius(owner, level)
                : BlockFinder.SummonRadius(owner.blockPosition(), blaze, level);
        if (!available(level, pos)) return;
        blaze.setTrueOwner(owner);
        blaze.moveTo(pos, 0.0F, 0.0F);
        MobUtil.moveDownToGround(blaze);
        if (!available(level, blaze.blockPosition()) || !level.noCollision(blaze)) return;
        blaze.setLimitedLife(life);
        blaze.setPersistenceRequired();
        ForgeEventFactory.onFinalizeSpawn(blaze, level, level.getCurrentDifficultyAt(blaze.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        spell.SummonSap(owner, blaze);
        spell.setTarget(owner, blaze);
        if (!level.addFreshEntity(blaze)) return;
        spell.uponSummon(level, owner, ItemStack.EMPTY, blaze);
        spell.summonAdvancement(owner, blaze);
        summonDown(owner, spell);
        spell.playSound(level, owner, ModSounds.SUMMON_SPELL_FIERY.get());
    }

    private static void castHogging(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, int idx) {
        SummonLead lead = event.context.getAttachment(SUMMON_LEAD);
        event.context.attachments.remove(SUMMON_LEAD);
        if (lead == null || lead.kind != SummonKind.HOGGING || lead.markerIndex != idx
                || !owner.isAlive() || owner.serverLevel() != level
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !(ModSpells.HOGGING instanceof HoggingSpell spell)) return;

        int limit = spell.summonLimit();
        List<BurningHoglin> owned = new ArrayList<>();
        level.getEntities(HOGLINS, m -> m.isAlive() && m.getTrueOwner() == owner
                        && !MainShadows.isAnyShadow(m),
                owned, limit);
        if (limit <= 0 || owned.size() >= limit || !EffectSummonSteed.INSTANCE.canSummon(owner) || !BlockFinder.hasChunksAt(owner)) return;

        int desired = lead.aoe > 0 ? 2 : 1;
        int count = Math.min(desired, limit - owned.size());
        int life = Math.max(40, (int) Math.round(100.0 * Math.max(0.4D, 1.0D + lead.duration)));
        float extraPower = (float) (event.spellStats.getAmpMultiplier() * 0.5D + event.spellStats.getAoeMultiplier() * 0.5D);

        boolean joined = false;
        for (int i = 0; i < count; i++) {
            BlockPos raw = BlockPos.containing(i == 0 ? MobUtil.getLeftPos(owner, 2) : MobUtil.getRightPos(owner, 2));
            if (!available(level, raw)) continue;
            BlockPos pos = BlockFinder.findGroundBelow(level, raw);
            if (!available(level, pos)) continue;
            BurningHoglin hoglin = new BurningHoglin(ModEntityType.BURNING_HOGLIN.get(), level);
            hoglin.setTrueOwner(owner);
            hoglin.setPos(Vec3.atBottomCenterOf(pos));
            hoglin.setLimitedLife(life);
            hoglin.setExplosionPower(Math.max(1.0F, hoglin.getExplosionPower() + extraPower));
            ForgeEventFactory.onFinalizeSpawn(hoglin, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
            spell.setTarget(owner, hoglin);
            if (level.addFreshEntity(hoglin)) {
                spell.uponSummon(level, owner, ItemStack.EMPTY, hoglin);
                spell.summonAdvancement(owner, hoglin);
                joined = true;
            }
        }
        if (joined) {
            summonDown(owner, spell);
            spell.playSound(level, owner, ModSounds.SUMMON_SPELL.get());
        }
    }

    private static boolean available(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }

    private static void summonDown(ServerPlayer owner, SummonSpell spell) {
        if (!SpellConfig.SummonDown.get()) return;
        var effect = GoetyEffects.SUMMON_DOWN.get();
        var prior = owner.getEffect(effect);
        int amplifier = prior == null ? 0 : Math.min(4, prior.getAmplifier() + 1);
        if (prior != null) owner.removeEffectNoUpdate(effect);
        owner.addEffect(new MobEffectInstance(effect, spell.SummonDownDuration(), amplifier, false, false, true));
    }
}
