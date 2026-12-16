package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.projectiles.Spike;
import com.Polarice3.Goety.common.entities.projectiles.ViciousTooth;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFangs;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGravity;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSenseMagic;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSnare;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.Set;

public final class SchoolIllagerFangs {
    private static final ResourceLocation TEETH_IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "illager_teeth_impact");
    private static final String ARMED = goety_outlands.MOD_ID + ":illager_fangs_armed";
    private static final Set<AbstractAugment> FANGS_ALLOWED = Set.of(
            AugmentAmplify.INSTANCE, AugmentDampen.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE,
            AugmentAccelerate.INSTANCE);

    private SchoolIllagerFangs() {}

    private enum Kind { FEAST, TEETH, SPIKE }

    private record TeethImpact(HitResult hit, BlockPos base) implements IContextAttachment {
        @Override public ResourceLocation id() { return TEETH_IMPACT; }
    }

    static boolean claims(EffectResolveEvent.Pre event) {
        return event.context.getPreviousContext() == null
                && kindForFangs(event.spell, event.context.getCurrentIndex() - 1) != null;
    }

    @Nullable
    private static Kind kindForFangs(Spell spell, int fangsIndex) {
        if (!GoetySchoolGlyphs.markedSchoolAt(spell, fangsIndex, EffectFangs.INSTANCE, GoetySchoolGlyphs.ILL, FANGS_ALLOWED)) return null;
        int i = fangsIndex - 1;
        while (i >= 1 && (spell.recipe.get(i) instanceof AbstractAugment || spell.recipe.get(i) == EffectDelay.INSTANCE)) i--;
        if (i < 1) return null;
        var lead = spell.recipe.get(i);
        var method = spell.getCastMethod();
        if (lead == EffectSenseMagic.INSTANCE && EffectSenseMagic.INSTANCE.isEnabled()
                && method == MethodSelf.INSTANCE && MethodSelf.INSTANCE.isEnabled()) return Kind.FEAST;
        if (lead == EffectGravity.INSTANCE && EffectGravity.INSTANCE.isEnabled()
                && GoetySchoolGlyphs.plainProjectileStart(spell, GoetySchoolGlyphs.ILL) >= 0) return Kind.TEETH;
        if (lead == EffectSnare.INSTANCE && EffectSnare.INSTANCE.isEnabled()
                && method == MethodTouch.INSTANCE && MethodTouch.INSTANCE.isEnabled()) return Kind.SPIKE;
        return null;
    }

    private static int pairedFangs(Spell spell, int leadIndex, Kind expected) {
        if (leadIndex < 1 || leadIndex >= spell.recipe.size()) return -1;
        int i = leadIndex + 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        while (i < spell.recipe.size() && spell.recipe.get(i) == EffectDelay.INSTANCE) {
            i++;
            while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment) i++;
        }
        return kindForFangs(spell, i) == expected ? i : -1;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberTeethImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner) || !EffectGravity.INSTANCE.isEnabled()) return;
        int first = GoetySchoolGlyphs.plainProjectileStart(resolver.spell, GoetySchoolGlyphs.ILL);
        if (first < 0) return;
        for (int i = first; i < resolver.spell.recipe.size(); i++) {
            if (resolver.spell.recipe.get(i) != EffectGravity.INSTANCE || pairedFangs(resolver.spell, i, Kind.TEETH) < 0) continue;
            HitResult hit = event.getHitResult();
            BlockPos base;
            if (hit instanceof EntityHitResult eh) base = eh.getEntity().blockPosition();
            else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) base = bh.getBlockPos().above();
            else return;
            // Split projectiles share one resolver; clone so each shot keeps its own hit, Delay queue, and Gravity stage.
            shot.spellResolver = resolver.clone();
            var context = shot.spellResolver.spellContext;
            context.delay(null);
            context.tag.remove(ARMED);
            context.attachments.put(TEETH_IMPACT, new TeethImpact(hit, base));
            return;
        }
    }

    @Nullable
    private static Kind leadKind(EffectResolveEvent event) {
        if (event.resolveEffect == EffectSenseMagic.INSTANCE) return Kind.FEAST;
        if (event.resolveEffect == EffectGravity.INSTANCE) return Kind.TEETH;
        if (event.resolveEffect == EffectSnare.INSTANCE) return Kind.SPIKE;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeEffect(EffectResolveEvent.Pre event) {
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int idx = event.context.getCurrentIndex() - 1;
        Kind lead = leadKind(event);
        if (lead != null) {
            if (pairedFangs(event.spell, idx, lead) >= 0) event.context.tag.remove(ARMED);
            return;
        }
        if (event.resolveEffect != EffectFangs.INSTANCE) return;
        Kind kind = kindForFangs(event.spell, idx);
        if (kind == null) return;
        event.setCanceled(true); // Never fall back to Ars fangs if this phrase was paired.
        int armed = event.context.tag.getInt(ARMED);
        event.context.tag.remove(ARMED);
        if (armed != idx || !owner.isAlive() || owner.serverLevel() != level) return;
        switch (kind) {
            case FEAST -> castFeast(level, owner, event);
            case TEETH -> castTeeth(level, owner, event);
            case SPIKE -> castSpikes(level, owner, event);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterLead(EffectResolveEvent.Post event) {
        Kind lead = leadKind(event);
        if (lead == null || !(event.world instanceof ServerLevel) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        int next = pairedFangs(event.spell, event.context.getCurrentIndex() - 1, lead);
        if (next < 0) return;
        if (lead == Kind.FEAST && !(event.rayTraceResult instanceof EntityHitResult eh && eh.getEntity() == owner)) return;
        if (lead == Kind.TEETH) {
            TeethImpact impact = event.context.getAttachment(TEETH_IMPACT);
            if (impact == null || impact.hit != event.rayTraceResult) return;
        }
        if (lead == Kind.SPIKE && (event.rayTraceResult == null || event.rayTraceResult.getType() == HitResult.Type.MISS)) return;
        event.context.tag.putInt(ARMED, next);
    }

    private static void castFeast(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event) {
        if (!(event.rayTraceResult instanceof EntityHitResult eh) || eh.getEntity() != owner) return;
        SpellStats stats = event.spellStats;
        double radius = Mth.clamp(ModSpells.FEAST.defaultStats().getRadius() + 4.0 * stats.getDurationMultiplier(), 4.0, 32.0);
        double baseDamage = SpellConfig.FangDamage.get().floatValue() * WandUtil.damageMultiply();
        int bonus = (int) Math.max(-baseDamage, EffectFangs.INSTANCE.AMP_VALUE.get() * stats.getAmpMultiplier());
        int accelerate = stats.getBuffCount(AugmentAccelerate.INSTANCE);
        int warmup = accelerate > 0 ? Math.max(-7, 1 - accelerate * 3) : 1;
        int cx = (int) owner.getX(), cy = (int) owner.getY(), cz = (int) owner.getZ();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(cx, cy, cz, cx, cy - 4, cz).inflate(radius))) {
            if (!entity.isAlive() || entity == owner || MobUtil.areAllies(entity, owner)) continue;
            BlockPos col = entity.blockPosition();
            if (!level.isInWorldBounds(col) || !level.getWorldBorder().isWithinBounds(col) || !level.hasChunkAt(col)) continue;
            float yaw = (float) Mth.atan2(entity.getZ() - owner.getZ(), entity.getX() - owner.getX());
            WandUtil.spawnFangs(owner, entity.getX(), entity.getZ(), entity.getY(), entity.getY() + 1.0D, yaw, warmup, bonus, 0, false, 0);
        }
        int poofs = level.getRandom().nextInt(35) + 10;
        for (int i = 0; i < poofs; i++) {
            level.sendParticles(ParticleTypes.POOF, owner.getX(), owner.getEyeY(), owner.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        }
        ModSpells.FEAST.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
    }

    private static void castTeeth(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event) {
        TeethImpact impact = event.context.getAttachment(TEETH_IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        BlockPos base = impact.base;
        if (!level.isInWorldBounds(base) || !level.getWorldBorder().isWithinBounds(base) || !level.hasChunkAt(base)) return;
        if (impact.hit instanceof BlockHitResult bh && !GoetySchoolGlyphs.mayAffectBlock(level, owner, bh.getBlockPos())) return;
        BlockPos.MutableBlockPos pos = base.mutable();
        for (int step = 0; step < 8 && pos.getY() + 1 < level.getMaxBuildHeight(); step++) {
            BlockPos next = pos.above();
            if (level.getBlockState(next).blocksMotion()) break;
            pos.move(Direction.UP);
        }
        if (!level.isInWorldBounds(pos) || !level.noCollision(new AABB(pos))) return;
        SpellStats stats = event.spellStats;
        ViciousTooth tooth = new ViciousTooth(ModEntityType.VICIOUS_TOOTH.get(), level);
        tooth.setPos(Vec3.atCenterOf(pos));
        tooth.setOwner(owner);
        float baseDamage = SpellConfig.ViciousToothDamage.get().floatValue() * WandUtil.damageMultiply();
        tooth.setExtraDamage((float) Math.max(-baseDamage + 1.0F, EffectFangs.INSTANCE.AMP_VALUE.get() * stats.getAmpMultiplier()));
        int hoverTime = level.getDifficulty() != Difficulty.HARD ? 60 : 40;
        int maxHover = Math.max(0, hoverTime - 5);
        int hoverOffset = 15 * stats.getBuffCount(AugmentAccelerate.INSTANCE) - (int) Math.round(20.0 * stats.getDurationMultiplier());
        tooth.hovering = Mth.clamp(hoverOffset, -60, maxHover);
        if (level.addFreshEntity(tooth)) {
            tooth.playSound(ModSounds.TOOTH_SPAWN.get());
            ModSpells.TEETH.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
        }
    }

    private static void castSpikes(ServerLevel level, ServerPlayer owner, EffectResolveEvent.Pre event) {
        HitResult hit = event.rayTraceResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS) return;
        SpellStats stats = event.spellStats;
        Vec3 target = hit.getLocation();
        double dx = target.x - owner.getX(), dz = target.z - owner.getZ();
        float facing = (owner.getYHeadRot() + 90.0F) * Mth.DEG_TO_RAD;
        float angle = dx == 0 && dz == 0 ? facing : (float) Mth.atan2(dz, dx);
        double low = Math.max(level.getMinBuildHeight(), Math.min(owner.getY(), target.y));
        double high = Math.min(level.getMaxBuildHeight() - 1, Math.max(owner.getY(), target.y) + 1.0D);
        int count = ModSpells.SHREDDING.defaultStats().getRange();
        float baseDamage = SpellConfig.SpikeDamage.get().floatValue();
        float extraDamage = (float) Math.max(-baseDamage + 0.5F, EffectFangs.INSTANCE.AMP_VALUE.get() * stats.getAmpMultiplier());
        int speed = 1 + stats.getBuffCount(AugmentAccelerate.INSTANCE);
        int lifeTicks = Mth.clamp(600 + (int) Math.round(160.0 * stats.getDurationMultiplier()), 120, 1200);
        for (int i = 0; i < count; i++) {
            double dist = 1.25D * (i + 1);
            spawnSpike(level, owner, owner.getX() + Mth.cos(angle) * dist, owner.getZ() + Mth.sin(angle) * dist,
                    low, high, angle, i / speed, extraDamage, lifeTicks);
        }
        ModSpells.SHREDDING.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL, 1.0F, 0.5F);
    }

    // Construct Spike directly to avoid WandUtil.spawnSpikes reading offhand focus enchantments.
    private static void spawnSpike(ServerLevel level, ServerPlayer owner, double x, double z, double low, double high,
                                   float yaw, int warmup, float extraDamage, int lifeTicks) {
        BlockPos pos = BlockPos.containing(x, high, z);
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return;
        boolean found = false;
        double yOffset = 0.0D;
        int minY = Math.max(level.getMinBuildHeight() + 1, Mth.floor(low) - 1);
        do {
            BlockPos below = pos.below();
            if (!level.isInWorldBounds(below)) break;
            BlockState belowState = level.getBlockState(below);
            if (belowState.isFaceSturdy(level, below, Direction.UP)) {
                if (!level.isEmptyBlock(pos)) {
                    VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                    if (!shape.isEmpty()) yOffset = shape.max(Direction.Axis.Y);
                }
                found = true;
                break;
            }
            pos = below;
        } while (pos.getY() >= minY);
        if (!found) return;
        Spike spike = new Spike(level, x, pos.getY() + yOffset, z, yaw, warmup, owner);
        spike.setExtraDamage(extraDamage);
        spike.setBurning(0);
        spike.setSoulEater(0);
        spike.lifeTicks = lifeTicks;
        level.addFreshEntity(spike);
    }
}
