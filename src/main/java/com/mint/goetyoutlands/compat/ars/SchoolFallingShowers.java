package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.client.particles.FoggyCloudParticleOption;
import com.Polarice3.Goety.common.entities.projectiles.IceSpike;
import com.Polarice3.Goety.common.entities.projectiles.Lavaball;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.ColorUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.EventQueue;
import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

public final class SchoolFallingShowers implements ITimedEvent {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "shower_impact");
    private static final FoggyCloudParticleOption FROST_CLOUD = new FoggyCloudParticleOption(new ColorUtil(MapColor.SNOW), 1.5F, 6);
    private static final FoggyCloudParticleOption METEOR_CLOUD_DARK = new FoggyCloudParticleOption(new ColorUtil(0x1a090d), 3.0F, 1);
    private static final FoggyCloudParticleOption METEOR_CLOUD_WARM = new FoggyCloudParticleOption(new ColorUtil(0x240d12), 3.0F, 1);
    private static final int FIRST_WAVE = 4;
    private static final int HEADROOM = 15;
    private static final int SCATTER_ATTEMPTS = 6;
    private static final int MAX_FLUID_SKIP = 16;
    private final WeakReference<ServerPlayer> caster;
    private final ResourceKey<Level> dimension;
    private final Site site;
    private final boolean frost;
    private final double radius;
    private final int interval, lifetime, drops;
    private final long start;
    private int next;

    private record Site(Vec3 center, BlockPos anchor, BlockPos struck) {
        boolean allowed(ServerLevel level, ServerPlayer player) {
            return GoetySchoolGlyphs.mayAffectBlock(level, player, struck)
                    && (anchor.equals(struck) || GoetySchoolGlyphs.mayAffectBlock(level, player, anchor));
        }
    }

    private record Impact(HitResult hit, Site site, boolean allowedAtHit) implements IContextAttachment {
        @Override public ResourceLocation id() { return IMPACT; }
    }

    private SchoolFallingShowers(ServerPlayer player, Site site, boolean frost, SpellStats stats) {
        this.site = site;
        this.frost = frost;
        caster = new WeakReference<>(player);
        dimension = player.serverLevel().dimension();
        start = player.serverLevel().getGameTime();
        radius = Mth.clamp(4.0 + 2.5 * stats.getAoeMultiplier(), 1.0, 15.0);
        interval = Mth.clamp(Math.round(20 - 4 * stats.getAccMultiplier()), 6, 40);
        lifetime = Math.max(FIRST_WAVE, (int) Mth.clamp(52 + 20 * stats.getDurationMultiplier(), 12, 172));
        drops = Math.max(1, 4 - stats.getBuffCount(AugmentDampen.INSTANCE));
        next = FIRST_WAVE;
    }

    // Read only the augments of this Linger; an ordinary augment can be on either side of the school.
    @Nullable private static GoetySchoolGlyphs.SchoolAugment schoolAt(Spell spell, int i) {
        if (i < 1 || i >= spell.recipe.size() || spell.recipe.get(i) != EffectLinger.INSTANCE || !EffectLinger.INSTANCE.isEnabled()) return null;
        GoetySchoolGlyphs.SchoolAugment school = null;
        for (int j = i + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment aug; j++) {
            if (aug instanceof GoetySchoolGlyphs.SchoolAugment mark) {
                if (school != null || !mark.isEnabled() || (mark != GoetySchoolGlyphs.FROST && mark != GoetySchoolGlyphs.NETHER)) return null;
                school = mark;
            }
        }
        return school;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberHit(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.level() instanceof ServerLevel level)
                || !(shot.getOwner() instanceof ServerPlayer player) || resolver.spell.getCastMethod() != MethodProjectile.INSTANCE
                || !MethodProjectile.INSTANCE.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, player)) return;
        var hit = event.getHitResult();
        if (hit.getType() == HitResult.Type.MISS) return;
        // A preceding Rune can consume a block hit, ignore a living hit, or be vetoed. Only the actual
        // resolving context below decides; a child never inherits the right to turn this hit into a shower.
        for (int i = 1; i < resolver.spell.recipe.size(); i++) {
            if (schoolAt(resolver.spell, i) != null) {
                Vec3 center = hit.getLocation();
                if (hit instanceof BlockHitResult b) {
                    var face = b.getDirection();
                    center = center.add(face.getStepX() * .001, face.getStepY() * .001, face.getStepZ() * .001);
                }
                BlockPos anchor = BlockPos.containing(center);
                var site = new Site(center, anchor, hit instanceof BlockHitResult b ? b.getBlockPos() : anchor);
                // Each real hit, including a split or pierce, owns its original recipient and pending delays.
                shot.spellResolver = resolver.clone();
                var context = shot.spellResolver.spellContext;
                context.delay(null);
                context.attachments.put(IMPACT, new Impact(hit, site, site.allowed(level, player)));
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveLinger(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectLinger.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer player) || !GoetySchoolGlyphs.rootPlayerBook(event.context, player)) return;
        Impact impact = event.context.getAttachment(IMPACT);
        if (impact == null || impact.hit != event.rayTraceResult) return;
        var school = schoolAt(event.spell, event.context.getCurrentIndex() - 1);
        if (school == null || !event.spellStats.hasBuff(school)) return;
        event.setCanceled(true); // Only replace Linger. In particular, never give its suffix to a falling projectile.
        if (!impact.allowedAtHit || !player.isAlive() || player.serverLevel() != level || !impact.site.allowed(level, player)) return;
        if (event.spellStats.isSensitive() && !(impact.hit instanceof BlockHitResult)) return;
        EventQueue.getServerInstance().addEvent(new SchoolFallingShowers(player, impact.site, school == GoetySchoolGlyphs.FROST, event.spellStats));
    }

    @Override public boolean isExpired() { return next > lifetime; }

    @Override public void tick(boolean serverSide) {
        ServerPlayer player = caster.get();
        if (!serverSide || player == null || player.isRemoved() || !player.isAlive() || player.serverLevel().dimension() != dimension) {
            next = lifetime + 1;
            return;
        }
        ServerLevel level = player.serverLevel();
        long age = level.getGameTime() - start;
        if (age < next) return;
        next = lifetime + 1;
        if (age > lifetime) return;
        try {
            if (!site.allowed(level, player)) return;
            next = (int) age + interval;
            dropWave(level, player);
        } catch (RuntimeException ex) {
            next = lifetime + 1;
            LOG.warn("Stopped falling shower at {} in {}", site.anchor, dimension.location(), ex);
        }
    }

    private void dropWave(ServerLevel level, ServerPlayer player) {
        BlockPos.MutableBlockPos pos = site.anchor.mutable();
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) return;
        double floorY = site.center.y;
        VoxelShape startShape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (!startShape.isEmpty()) {
            double top = pos.getY() + startShape.max(Direction.Axis.Y);
            if ((top < pos.getY() + 1.0 && site.center.y >= top - 0.01) || !Block.isFaceFull(startShape, Direction.UP)) {
                pos.move(Direction.UP);
                floorY = Math.max(floorY, Math.min(top, pos.getY()));
            } else {
                return;
            }
        }
        int skippedFluid = 0;
        while (skippedFluid < MAX_FLUID_SKIP && level.isInWorldBounds(pos) && level.hasChunkAt(pos)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && !level.getFluidState(pos).isEmpty()) {
            pos.move(Direction.UP);
            floorY = pos.getY();
            skippedFluid++;
        }
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty()
                || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return;

        // Search upward from the impact column so projectiles never spawn above an intervening roof.
        int baseAirY = pos.getY();
        int clear = 0;
        while (clear < HEADROOM && level.isInWorldBounds(pos) && level.hasChunkAt(pos)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getFluidState(pos).isEmpty()) {
            clear++;
            pos.move(Direction.UP);
        }
        double ceilingY = baseAirY + clear;
        double minClear = frost ? 1.0 : 1.25;
        if (ceilingY - floorY < minClear) return;
        double maxSpawnY = ceilingY - (frost ? 0.5 : 1.1);
        double minSpawnY = Math.min(maxSpawnY, Math.max(floorY + (frost ? 0.5 : 0.15), maxSpawnY - 3.0));
        float velocity = frost ? ModSpells.BLIZZARD.defaultStats().getVelocity() : 0.0F;
        for (int i = 0; i < drops; i++) {
            dropOne(level, player, baseAirY, minSpawnY, maxSpawnY, velocity);
        }
    }

    private void dropOne(ServerLevel level, ServerPlayer player, int baseAirY, double minSpawnY, double maxSpawnY, float velocity) {
        RandomSource random = level.getRandom();
        double aimSpread = Math.min(radius * 0.35, 3.0);
        for (int attempt = 0; attempt <= SCATTER_ATTEMPTS; attempt++) {
            boolean fallback = attempt == SCATTER_ATTEMPTS;
            double x = site.center.x;
            double z = site.center.z;
            double y = maxSpawnY;
            Vec3 aim = site.center;
            if (!fallback) {
                double dist = radius * Math.sqrt(random.nextDouble());
                double angle = random.nextDouble() * (Math.PI * 2.0);
                x += Math.cos(angle) * dist;
                z += Math.sin(angle) * dist;
                y = Mth.lerp(random.nextDouble(), minSpawnY, maxSpawnY);
                double aimDist = aimSpread * Math.sqrt(random.nextDouble());
                double aimAngle = random.nextDouble() * (Math.PI * 2.0);
                aim = new Vec3(site.center.x + Math.cos(aimAngle) * aimDist, site.center.y, site.center.z + Math.sin(aimAngle) * aimDist);
            }
            BlockPos spawnPos = BlockPos.containing(x, y, z);
            if (!GoetySchoolGlyphs.mayAffectBlock(level, player, spawnPos) || !level.getFluidState(spawnPos).isEmpty()
                    || !level.getBlockState(spawnPos).getCollisionShape(level, spawnPos).isEmpty()) continue;
            Vec3 spawnVec = new Vec3(x, y, z);
            Vec3 columnVec = new Vec3(site.center.x, y, site.center.z);
            Vec3 checkAim = new Vec3(aim.x, Math.min(y, baseAirY + 0.5), aim.z);
            if (!fallback && (!isOpenSegment(level, columnVec, spawnVec) || !isOpenSegment(level, spawnVec, checkAim))) continue;

            Vec3 dir = aim.subtract(spawnVec);
            if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(0, -1, 0);
            Projectile projectile;
            if (frost) {
                IceSpike spike = new IceSpike(player, level);
                spike.setRain(true);
                spike.setPos(x, y, z);
                float scatter = random.nextFloat() < 0.25F ? random.nextFloat() : 20.0F + random.nextFloat() * 10.0F;
                spike.shoot(dir.x, dir.y, dir.z, velocity + 1.5F * random.nextFloat(), scatter);
                projectile = spike;
            } else {
                Lavaball meteor = new Lavaball(level, x, y, z, dir.x, dir.y, dir.z);
                meteor.setOwner(player);
                meteor.setUpgraded(true);
                meteor.setDangerous(false); // Keep rain from breaking blocks or starting fires.
                projectile = meteor;
            }
            var box = projectile.getBoundingBox();
            if (!level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                    || !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(projectile, box)
                    || !level.addFreshEntity(projectile)) continue;

            if (frost) {
                level.sendParticles(FROST_CLOUD, x, y, z, 1, 0, 0, 0, 0);
                ModSpells.BLIZZARD.playSound(level, projectile, ModSounds.ICE_SPIKE_CAST.get(), 2.0F,
                        1.0F / (random.nextFloat() * 0.4F + 1.2F) + 0.5F);
            } else {
                Vec3 puff = spawnVec.offsetRandom(random, 1.5F);
                level.sendParticles(METEOR_CLOUD_DARK, puff.x, puff.y, puff.z, 1, 0, 0, 0, 0);
                level.sendParticles(METEOR_CLOUD_WARM, x, y, z, 1, 0, 0, 0, 0);
                ModSpells.METEOR_SHOWER.playSound(level, projectile, SoundEvents.GHAST_SHOOT, 2.0F,
                        (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F);
            }
            return;
        }
    }

    private static boolean isOpenSegment(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = Math.max(1, Mth.ceil(from.distanceTo(to) * 2.0));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            pos.set(Mth.lerp(t, from.x, to.x), Mth.lerp(t, from.y, to.y), Mth.lerp(t, from.z, to.z));
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)
                    || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
