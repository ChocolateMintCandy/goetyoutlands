package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.SpriteMob;
import com.Polarice3.Goety.common.entities.projectiles.ElectroOrb;
import com.Polarice3.Goety.common.entities.util.MagicLightningTrap;
import com.Polarice3.Goety.common.events.TimedEvents;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.common.magic.spells.storm.BoltingSpell;
import com.Polarice3.Goety.common.magic.spells.storm.ElectroOrbSpell;
import com.Polarice3.Goety.common.magic.spells.storm.SpriteSpell;
import com.Polarice3.Goety.common.network.ModNetwork;
import com.Polarice3.Goety.common.network.server.SThunderBoltPacket;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.ColorUtil;
import com.Polarice3.Goety.utils.MathHelper;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.EventQueue;
import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarm;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLeap;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLightning;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSenseMagic;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonVex;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Storm-school linkages completing the Storm roster:
 * - Thunderbolt:  Projectile -> Harm -> [Delay] -> Lightning + STORM
 * - Electrocute:  Projectile -> Sense Magic -> Lightning + STORM
 * - Sprightly:    Self -> Summon Vex -> [Delay] -> Lightning + STORM
 * - Bolting:      Self -> Leap -> [Delay] -> Lightning + STORM
 * - Thunderstorm: Projectile -> Linger -> Lightning + STORM
 */
public final class SchoolStormSpells {
    private static final ResourceLocation ELECTRO_CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "storm_electro_cast");
    private static final ResourceLocation HIT_IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "storm_hit_impact");
    private static final ResourceLocation LEAD_PARAMS = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "storm_lead_params");
    private static final String SPRITE_RECALL = goety_outlands.MOD_ID + ":storm_sprite_recall";

    private static final EntityTypeTest<Entity, SpriteMob> SPRITES = EntityTypeTest.forClass(SpriteMob.class);
    private static final Set<AbstractAugment> LIGHTNING_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE);

    private SchoolStormSpells() {}

    private enum LeadKind { THUNDERBOLT, SPRITE, BOLTING, THUNDERSTORM }

    private static final class ElectroCastState implements IContextAttachment {
        boolean sounded;
        @Override public ResourceLocation id() { return ELECTRO_CAST; }
    }

    private record Impact(HitResult hit) implements IContextAttachment {
        @Override public ResourceLocation id() { return HIT_IMPACT; }
    }

    private record LeadParams(LeadKind kind, int lightningIndex, double amp, double aoe, double duration, double acc)
            implements IContextAttachment {
        @Override public ResourceLocation id() { return LEAD_PARAMS; }
    }

    // --- Matchers ---

    private static int electroSenseIndex(Spell spell) {
        int i = GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.STORM);
        if (i < 0 || i >= spell.recipe.size() || !EffectSenseMagic.INSTANCE.isEnabled()
                || spell.recipe.get(i) != EffectSenseMagic.INSTANCE) return -1;
        int j = i + 1;
        while (j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            j++;
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, j, EffectLightning.INSTANCE, GoetySchoolGlyphs.STORM, LIGHTNING_ALLOWED) ? i : -1;
    }

    private static int electroLightningIndex(Spell spell, int senseIndex) {
        int j = senseIndex + 1;
        while (j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment) j++;
        return j;
    }

    private static int lightningAfter(Spell spell, int leadIndex, boolean allowDelay) {
        int i = leadIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment) return -1;
            i++;
        }
        if (allowDelay) {
            while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
                i++;
                while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
            }
        }
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectLightning.INSTANCE, GoetySchoolGlyphs.STORM, LIGHTNING_ALLOWED) ? i : -1;
    }

    private static int thunderboltAfter(Spell spell, int harmIndex) {
        if (harmIndex < 1 || harmIndex >= spell.recipe.size()
                || GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.STORM) < 0
                || !EffectHarm.INSTANCE.isEnabled() || spell.recipe.get(harmIndex) != EffectHarm.INSTANCE) return -1;
        return lightningAfter(spell, harmIndex, true);
    }

    private static int thunderstormAfter(Spell spell, int lingerIndex) {
        if (lingerIndex < 1 || lingerIndex >= spell.recipe.size()
                || GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.STORM) < 0
                || !EffectLinger.INSTANCE.isEnabled() || spell.recipe.get(lingerIndex) != EffectLinger.INSTANCE) return -1;
        return lightningAfter(spell, lingerIndex, false);
    }

    private static int spriteAfter(Spell spell, int vexIndex) {
        if (vexIndex < 1 || vexIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectSummonVex.INSTANCE.isEnabled() || spell.recipe.get(vexIndex) != EffectSummonVex.INSTANCE) return -1;
        return lightningAfter(spell, vexIndex, true);
    }

    private static int boltingAfter(Spell spell, int leapIndex) {
        if (leapIndex < 1 || leapIndex >= spell.recipe.size()
                || spell.getCastMethod() != MethodSelf.INSTANCE || !MethodSelf.INSTANCE.isEnabled()
                || !EffectLeap.INSTANCE.isEnabled() || spell.recipe.get(leapIndex) != EffectLeap.INSTANCE) return -1;
        return lightningAfter(spell, leapIndex, true);
    }

    private static boolean hasSprite(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (spriteAfter(spell, i) >= 0) return true;
        }
        return false;
    }

    private static int countAugment(Spell spell, int effectIndex, AbstractAugment target) {
        int count = 0;
        for (int j = effectIndex + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug == target) count++;
        }
        return count;
    }

    // --- Event Listeners ---

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer owner) || !GoetySchoolGlyphs.STORM.isEnabled()
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        if (electroSenseIndex(event.spell) >= 0) {
            event.context.attachments.put(ELECTRO_CAST, new ElectroCastState());
        }
        if (hasSprite(event.spell)) {
            event.context.tag.putBoolean(SPRITE_RECALL, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onProjectileSpawn(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        int senseIdx = electroSenseIndex(resolver.spell);
        if (senseIdx < 0) return;
        ElectroCastState state = resolver.spellContext.getAttachment(ELECTRO_CAST);
        if (state == null) return;

        int lightIdx = electroLightningIndex(resolver.spell, senseIdx);
        int speedMod = 0;
        for (int i = 1; i < senseIdx; i++) {
            var part = resolver.spell.recipe.get(i);
            if (part == AugmentAccelerate.INSTANCE) speedMod++;
            else if (part == AugmentDecelerate.INSTANCE) speedMod--;
        }
        int rangeMod = countAugment(resolver.spell, senseIdx, AugmentExtendTime.INSTANCE)
                - countAugment(resolver.spell, senseIdx, AugmentDurationDown.INSTANCE);
        int amp = countAugment(resolver.spell, lightIdx, AugmentAmplify.INSTANCE)
                - countAugment(resolver.spell, lightIdx, AugmentDampen.INSTANCE);

        int range = Mth.clamp(32 + rangeMod * 8, 12, 64);
        LivingEntity target = ModSpells.ELECTROCUTE instanceof ElectroOrbSpell orbSpell ? orbSpell.getTarget(owner, range) : null;
        Vec3 dir = shot.getDeltaMovement().lengthSqr() > 1.0E-6 ? shot.getDeltaMovement().normalize() : owner.getViewVector(1.0F);
        float speed = Mth.clamp(0.66F + speedMod * 0.15F, 0.3F, 1.5F);

        ElectroOrb orb = new ElectroOrb(level, owner, target);
        orb.setPos(shot.getX(), shot.getY(), shot.getZ());
        orb.setExtraDamage(amp);
        orb.setStaff(false);
        orb.shoot(dir.x, dir.y, dir.z, speed, 3.0F);

        event.setCanceled(true);
        if (level.addFreshEntity(orb) && !state.sounded) {
            state.sounded = true;
            ModSpells.ELECTROCUTE.playSound(level, owner, ModSounds.SHOCK_CAST.get());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberProjectileImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.STORM);
        if (first < 0) return;
        HitResult hit = event.getHitResult();
        if (hit.getType() == HitResult.Type.MISS) return;

        boolean matched = false;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (thunderboltAfter(resolver.spell, i) >= 0 || thunderstormAfter(resolver.spell, i) >= 0) {
                matched = true;
                break;
            }
        }
        if (!matched) return;
        shot.spellResolver = resolver.clone();
        var context = shot.spellResolver.spellContext;
        context.delay(null);
        context.attachments.remove(LEAD_PARAMS);
        context.attachments.put(HIT_IMPACT, new Impact(hit));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.STORM.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        var effect = event.resolveEffect;

        // Electrocute fallback cancellation.
        if (effect == EffectSenseMagic.INSTANCE || effect == EffectLightning.INSTANCE) {
            int senseIdx = electroSenseIndex(event.spell);
            if (senseIdx >= 0 && (idx == senseIdx || idx == electroLightningIndex(event.spell, senseIdx))) {
                event.setCanceled(true);
                return;
            }
        }

        if (effect == EffectHarm.INSTANCE) {
            int lightIdx = thunderboltAfter(event.spell, idx);
            if (lightIdx < 0) return;
            event.setCanceled(true); // Never deal Ars Harm damage for Thunderbolt.
            event.context.attachments.put(LEAD_PARAMS, new LeadParams(
                    LeadKind.THUNDERBOLT, lightIdx, event.spellStats.getAmpMultiplier(), 0.0D, 0.0D, 0.0D));
            return;
        }

        if (effect == EffectLinger.INSTANCE) {
            int lightIdx = thunderstormAfter(event.spell, idx);
            if (lightIdx < 0) return;
            event.setCanceled(true); // Never spawn an Ars lingering cloud for Thunderstorm.
            SpellStats stats = event.spellStats;
            event.context.attachments.put(LEAD_PARAMS, new LeadParams(
                    LeadKind.THUNDERSTORM, lightIdx, 0.0D, stats.getAoeMultiplier(), stats.getDurationMultiplier(), stats.getAccMultiplier()));
            return;
        }

        if (effect == EffectSummonVex.INSTANCE) {
            int lightIdx = spriteAfter(event.spell, idx);
            if (lightIdx < 0) return;
            event.setCanceled(true); // Never spawn Ars vexes or summoning sickness for Sprightly.
            event.context.attachments.put(LEAD_PARAMS, new LeadParams(
                    LeadKind.SPRITE, lightIdx, 0.0D, 0.0D, event.spellStats.getDurationMultiplier(), 0.0D));
            return;
        }

        if (effect == EffectLeap.INSTANCE) {
            int lightIdx = boltingAfter(event.spell, idx);
            if (lightIdx < 0) return;
            event.setCanceled(true); // Never double-leap for Bolting.
            event.context.attachments.put(LEAD_PARAMS, new LeadParams(
                    LeadKind.BOLTING, lightIdx, event.spellStats.getAmpMultiplier(), 0.0D, 0.0D, 0.0D));
            return;
        }

        if (effect == EffectLightning.INSTANCE) {
            LeadParams params = event.context.getAttachment(LEAD_PARAMS);
            if (params == null || params.lightningIndex != idx) return;
            event.context.attachments.remove(LEAD_PARAMS);
            event.setCanceled(true); // Never summon a vanilla Ars lightning bolt.
            if (!owner.isAlive() || owner.serverLevel() != level) return;
            switch (params.kind) {
                case THUNDERBOLT -> castThunderbolt(level, owner, event, params);
                case THUNDERSTORM -> castThunderstorm(level, owner, event, params);
                case SPRITE -> castSprite(level, owner, event, params);
                case BOLTING -> castBolting(level, owner, event, params);
            }
        }
    }

    // --- Spell Implementations ---

    private static void castThunderbolt(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, LeadParams params) {
        Impact impact = event.context.getAttachment(HIT_IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;

        float baseDamage = SpellConfig.ThunderboltDamage.get().floatValue() * WandUtil.damageMultiply();
        float damage = Math.max(1.0F, baseDamage + (float) (params.amp + event.spellStats.getAmpMultiplier()));
        int spasmsSeconds = Math.max(1, (int) Math.round(5.0D + 3.0D * event.spellStats.getDurationMultiplier()));
        ColorUtil color = new ColorUtil(0xb1abf1);
        Vec3 eye = owner.getEyePosition();

        Optional<BlockPos> rod = BlockFinder.findLightningRod(level, BlockPos.containing(impact.hit.getLocation()), 8);
        if (rod.isPresent()) {
            BlockPos rp = rod.get();
            ModNetwork.sendToALL(new SThunderBoltPacket(eye, new Vec3(rp.getX(), rp.getY(), rp.getZ()), color, 10));
            ModSpells.THUNDERBOLT.playSound(level, owner, ModSounds.THUNDERBOLT.get());
            return;
        }

        LivingEntity living = impact.hit instanceof EntityHitResult eh ? MobUtil.getLivingTarget(eh.getEntity()) : null;
        if (living != null && living != owner && !MobUtil.areAllies(owner, living)
                && ForgeHooks.onLivingAttack(living, ModDamageSource.directShock(owner), damage)) {
            Vec3 dest = new Vec3(living.getX(), living.getY() + living.getBbHeight() / 2.0D, living.getZ());
            ModNetwork.sendToALL(new SThunderBoltPacket(eye, dest, color, 10));
            if (living.hurt(ModDamageSource.directShock(owner), damage)) {
                float chance = 0.05F;
                if (level.isThundering() && level.isRainingAt(living.blockPosition())) chance += 0.25F;
                if (level.random.nextFloat() <= chance) {
                    living.addEffect(new MobEffectInstance(GoetyEffects.SPASMS.get(), MathHelper.secondsToTicks(spasmsSeconds)));
                }
            }
            ModSpells.THUNDERBOLT.playSound(level, owner, ModSounds.THUNDERBOLT.get());
        } else {
            Vec3 dest = impact.hit instanceof BlockHitResult bh
                    ? Vec3.atCenterOf(bh.getBlockPos())
                    : impact.hit.getLocation();
            ModNetwork.sendToALL(new SThunderBoltPacket(eye, dest, color, 10));
            ModSpells.THUNDERBOLT.playSound(level, owner, ModSounds.THUNDERBOLT.get());
        }
    }

    private static void castThunderstorm(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, LeadParams params) {
        Impact impact = event.context.getAttachment(HIT_IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;

        BlockPos center = impact.hit instanceof BlockHitResult bh
                ? bh.getBlockPos().above()
                : BlockPos.containing(impact.hit.getLocation());
        if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, center)) return;

        int radius = Mth.clamp((int) Math.round(8.0D + params.aoe * 2.0D), 4, 18);
        int interval = Mth.clamp((int) Math.round(6.0D - params.acc), 2, 12);
        int lifetime = Mth.clamp((int) Math.round(60.0D + (params.duration + event.spellStats.getDurationMultiplier()) * 20.0D), 20, 180);
        float extraDamage = (float) event.spellStats.getAmpMultiplier();
        float extraTrapRadius = (float) Math.max(0.0D, params.aoe * 0.5D);

        EventQueue.getServerInstance().addEvent(new ThunderstormWave(level, owner, center, radius, interval, lifetime, extraDamage, extraTrapRadius));
    }

    private static void castSprite(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, LeadParams params) {
        if (!(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !(ModSpells.SPRIGHTLY instanceof SpriteSpell spell)) return;

        boolean recall = event.context.tag.getBoolean(SPRITE_RECALL);
        int limit = spell.summonLimit();
        List<SpriteMob> owned = new ArrayList<>();
        level.getEntities(SPRITES, s -> s.isAlive() && s.getTrueOwner() == owner
                        && (recall || !MainShadows.isAnyShadow(s)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (SpriteMob mob : owned) spell.teleportServants(owner, mob);
            spell.commonResultHit(level, owner);
            return;
        }
        if (limit <= 0 || owned.size() >= limit || !EffectSummonVex.INSTANCE.canSummon(owner) || !BlockFinder.hasChunksAt(owner)) return;

        int extraTicks = (int) Math.round(20.0 * (EffectSummonVex.INSTANCE.EXTEND_TIME.get() * params.duration
                + 10.0 * event.spellStats.getDurationMultiplier()));
        int life = MobUtil.getSummonLifespan(level) + extraTicks;
        if (life <= 0) return;

        BlockPos pos = owner.blockPosition().offset(-2 + owner.getRandom().nextInt(5), 1, -2 + owner.getRandom().nextInt(5));
        if (!available(level, pos)) return;
        SpriteMob sprite = new SpriteMob(ModEntityType.SPRITE.get(), level);
        sprite.setTrueOwner(owner);
        sprite.moveTo(pos, owner.getYRot(), 0.0F);
        sprite.setLimitedLife(life);
        ForgeEventFactory.onFinalizeSpawn(sprite, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
        int potency = Math.max(0, (int) Math.round(event.spellStats.getAmpMultiplier()));
        spell.buffSummon(owner, sprite, potency);
        spell.SummonSap(owner, sprite);
        spell.setTarget(owner, sprite);
        if (!level.addFreshEntity(sprite)) return;
        spell.summonAdvancement(owner, sprite);
        summonDown(owner, spell);
        spell.playSound(level, owner, ModSounds.SUMMON_SPELL.get());
    }

    private static void castBolting(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event, LeadParams params) {
        if (!(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner) return;

        double power = Mth.clamp(2.5D + params.amp * 0.25D, 1.0D, 4.5D);
        float extraDamage = (float) (params.amp + event.spellStats.getAmpMultiplier());

        owner.hurtMarked = true;
        owner.setOnGround(false);
        Vec3 motion = owner.getLookAngle().scale(power);
        owner.setDeltaMovement(motion.x, motion.y, motion.z);
        owner.hasImpulse = true;
        owner.fallDistance = 0.0F;
        TimedEvents.submitTask("goety:bolting", new BoltingSpell.BoltingDashTask(owner.getUUID(), level, false, extraDamage));
        ModSpells.BOLTING.playSound(level, owner, ModSounds.HEAVY_WOOSH.get(), 3.0F, 1.0F);
        ModSpells.BOLTING.playSound(level, owner, ModSounds.REDSTONE_EXPLODE.get(), 3.0F, 1.0F);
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

    // --- Timed Thunderstorm Wave ---

    private static final class ThunderstormWave implements ITimedEvent {
        private final WeakReference<ServerPlayer> ownerRef;
        private final ResourceKey<Level> dimension;
        private final BlockPos center;
        private final int radius;
        private final int interval;
        private final int lifetime;
        private final float extraDamage;
        private final float extraTrapRadius;
        private final long start;
        private int nextTick = 0;

        ThunderstormWave(ServerLevel level, ServerPlayer owner, BlockPos center, int radius, int interval,
                         int lifetime, float extraDamage, float extraTrapRadius) {
            this.ownerRef = new WeakReference<>(owner);
            this.dimension = level.dimension();
            this.center = center;
            this.radius = radius;
            this.interval = interval;
            this.lifetime = lifetime;
            this.extraDamage = extraDamage;
            this.extraTrapRadius = extraTrapRadius;
            this.start = level.getGameTime();
        }

        @Override
        public void tick(boolean serverSide) {
            ServerPlayer owner = ownerRef.get();
            if (!serverSide || owner == null || !owner.isAlive() || owner.isRemoved()
                    || owner.serverLevel().dimension() != dimension) {
                nextTick = lifetime + 1;
                return;
            }
            ServerLevel level = owner.serverLevel();
            long age = level.getGameTime() - start;
            if (age < nextTick) return;
            if (age > lifetime || !level.hasChunkAt(center)) {
                nextTick = lifetime + 1;
                return;
            }
            nextTick += interval;

            BlockPos bp1 = center.offset(level.random.nextInt(-radius, radius + 1), 0, level.random.nextInt(-radius, radius + 1));
            BlockPos bp2 = center.offset(level.random.nextInt(-radius, radius + 1), 0, level.random.nextInt(-radius, radius + 1));
            BlockPos chosen = level.hasChunkAt(bp1) && level.getEntitiesOfClass(MagicLightningTrap.class, new AABB(bp1)).isEmpty()
                    ? bp1 : bp2;
            if (!GoetySchoolGlyphs.mayAffectBlock(level, owner, chosen)) return;
            Vec3 pos = Vec3.atBottomCenterOf(chosen);
            MagicLightningTrap trap = new MagicLightningTrap(level, pos.x, pos.y, pos.z);
            trap.setOwner(owner);
            trap.setDuration(40);
            trap.setDamage(Math.max(1.0F, trap.getDamage() + extraDamage));
            trap.setRadius(trap.radius() + extraTrapRadius);
            MobUtil.moveDownToGround(trap);
            if (available(level, trap.blockPosition())) {
                level.addFreshEntity(trap);
            }
        }

        @Override
        public boolean isExpired() {
            return nextTick > lifetime;
        }
    }
}
