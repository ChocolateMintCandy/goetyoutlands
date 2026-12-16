package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.FoggyCloudParticleOption;
import com.Polarice3.Goety.common.entities.projectiles.RainArrow;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.ColorUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.EventQueue;
import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDurationDown;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSensitive;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

import java.lang.ref.WeakReference;
import java.util.Set;

public final class SchoolArrowRain implements ITimedEvent {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int FIRST_WAVE = 4;
    private static final Set<AbstractAugment> ALLOWED = Set.of(
            AugmentAOE.INSTANCE, AugmentAccelerate.INSTANCE, AugmentDecelerate.INSTANCE,
            AugmentExtendTime.INSTANCE, AugmentDurationDown.INSTANCE, AugmentDampen.INSTANCE,
            AugmentSensitive.INSTANCE);
    private static final FoggyCloudParticleOption CLOUD = new FoggyCloudParticleOption(new ColorUtil(0x4b4b4b), 1.5F, 6);

    private final WeakReference<ServerPlayer> owner;
    private final ResourceKey<Level> dimension;
    private final Vec3 impact;
    private final BlockPos column;
    private final long start;
    private final double radius;
    private final int interval;
    private final int lifetime;
    private final int arrowsPerWave;
    private int nextWave = FIRST_WAVE;

    private SchoolArrowRain(ServerLevel level, ServerPlayer player, HitResult hit, SpellStats stats) {
        owner = new WeakReference<>(player);
        dimension = level.dimension();
        impact = hit.getLocation(); // Snapshot the impact, not the entity that was hit or the caster's gaze.
        if (hit instanceof BlockHitResult block) {
            Direction face = block.getDirection();
            column = BlockPos.containing(impact.x + face.getStepX() * 0.001, impact.y, impact.z + face.getStepZ() * 0.001);
        } else column = BlockPos.containing(impact);
        start = level.getGameTime();
        radius = Mth.clamp(4.0 + 2.5 * stats.getAoeMultiplier(), 1.0, 15.0);
        interval = Mth.clamp((int) Math.round(20.0 - 4.0 * stats.getAccMultiplier()), 6, 40);
        lifetime = Math.max(FIRST_WAVE, Mth.clamp((int) Math.round(52.0 + 20.0 * stats.getDurationMultiplier()), 12, 172));
        arrowsPerWave = Math.max(1, 4 - stats.getBuffCount(AugmentDampen.INSTANCE));
    }

    private static boolean projectileBook(SpellResolver resolver, ServerPlayer player) {
        return resolver.spell.getCastMethod() == MethodProjectile.INSTANCE && GoetySchoolGlyphs.MAGIC.isEnabled()
                && EffectLinger.INSTANCE.isEnabled() && EffectLinger.INSTANCE.isRealPlayer(player)
                && GoetySchoolGlyphs.isAllowedCasterTool(resolver.spellContext);
    }

    private static boolean rainAt(Spell spell, int i) {
        return GoetySchoolGlyphs.markedSchoolAt(spell, i, EffectLinger.INSTANCE, GoetySchoolGlyphs.MAGIC, ALLOWED);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void isolateImpact(SpellProjectileHitEvent event) {
        EntityProjectileSpell shot = event.getProjectile();
        SpellResolver resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null
                || !(shot.getOwner() instanceof ServerPlayer player) || !projectileBook(resolver, player)) return;
        for (int i = 1; i < resolver.spell.recipe.size(); i++) {
            if (!rainAt(resolver.spell, i)) continue;
            // Ars splits share one resolver. A second impact must not replace the first delay's hit or cursor.
            shot.spellResolver = resolver.clone();
            shot.spellResolver.spellContext.delay(null);
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveLinger(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectLinger.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer player) || !projectileBook(event.resolver, player)
                || !rainAt(event.spell, event.context.getCurrentIndex() - 1)
                || event.rayTraceResult.getType() == HitResult.Type.MISS) return;
        event.setCanceled(true); // Skip only Linger. Ars resolves the suffix once on the original hit.
        if (event.spellStats.isSensitive()
                && !(event.rayTraceResult instanceof BlockHitResult && event.rayTraceResult.getType() == HitResult.Type.BLOCK)) return;
        if (player.isAlive() && player.serverLevel() == level)
            EventQueue.getServerInstance().addEvent(new SchoolArrowRain(level, player, event.rayTraceResult, event.spellStats));
    }

    @Override
    public void tick(boolean serverSide) {
        ServerPlayer player = owner.get();
        if (!serverSide || player == null || !player.isAlive() || player.isRemoved() || player.serverLevel().dimension() != dimension) {
            nextWave = lifetime + 1;
            return;
        }
        ServerLevel level = player.serverLevel();
        long age = level.getGameTime() - start;
        if (age < nextWave) return;
        if (age > lifetime || !level.hasChunkAt(column)) {
            nextWave = lifetime + 1;
            return;
        }
        nextWave += interval;
        try {
            dropWave(level, player);
        } catch (RuntimeException ex) {
            nextWave = lifetime + 1;
            LOGGER.warn("Stopped arrow rain at {} in {}", column, dimension.location(), ex);
        }
    }

    @Override
    public boolean isExpired() {
        return nextWave > lifetime;
    }

    private void dropWave(ServerLevel level, ServerPlayer player) {
        // Find headroom before scattering, so rain cannot start above a low ceiling or load a neighboring chunk.
        BlockPos.MutableBlockPos pos = column.mutable();
        for (int i = 0; i < 16 && pos.getY() + 1 < level.getMaxBuildHeight(); i++) {
            pos.move(Direction.UP);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                pos.move(Direction.DOWN);
                break;
            }
        }
        double height = pos.getY() + 0.5 - impact.y;
        if (height < 0.5) return;
        float velocity = ModSpells.ARROW_RAIN.defaultStats().getVelocity();
        for (int i = 0; i < arrowsPerWave; i++) dropArrow(level, player, pos, height, velocity);
    }

    private void dropArrow(ServerLevel level, ServerPlayer player, BlockPos.MutableBlockPos pos, double height, float velocity) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt <= 6; attempt++) {
            double dy = height - random.nextDouble() * Math.min(3, height - 0.5);
            double r = attempt == 6 ? 0 : Math.sqrt(random.nextDouble()) * radius;
            double angle = random.nextDouble() * Mth.TWO_PI;
            double dx = Math.cos(angle) * r, dz = Math.sin(angle) * r;
            double x = impact.x + dx, y = impact.y + dy, z = impact.z + dz;
            pos.set(x, y, z);
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)
                    || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) continue;
            RainArrow arrow = new RainArrow(level, player);
            arrow.setPos(x, y, z);
            float scatter = random.nextFloat() < 0.25F ? random.nextFloat() : 20 + 10 * random.nextFloat();
            arrow.shoot(-dx, -dy, -dz, velocity + 1.5F * random.nextFloat(), scatter);
            arrow.setBaseDamage(arrow.getBaseDamage() + SpellConfig.ArrowRainExtraDamage.get());
            if (level.addFreshEntity(arrow)) {
                level.sendParticles(CLOUD, x, y, z, 1, 0, 0, 0, 0);
                ModSpells.ARROW_RAIN.playSound(level, arrow, SoundEvents.ARROW_SHOOT, 2, 1 / (random.nextFloat() * 0.4F + 1.2F) + 0.5F);
            }
            return;
        }
    }
}
