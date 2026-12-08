package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.IceSpike;
import com.Polarice3.Goety.common.entities.projectiles.Lavaball;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.init.ModSounds;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

public final class SchoolFallingShowers implements ITimedEvent {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "shower_impact");
    private static final int HEADROOM = 12;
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
            return player.mayBuild() && GoetySchoolGlyphs.mayAffectBlock(level, player, struck)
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
        radius = Mth.clamp(3 + 3 * stats.getAoeMultiplier(), 1, 15);
        interval = Mth.clamp(Math.round(20 - 2 * stats.getAccMultiplier()), 6, 40);
        lifetime = Math.max(interval, (int) Mth.clamp(70 + 20 * stats.getDurationMultiplier(), 20, 190));
        drops = stats.hasBuff(AugmentDampen.INSTANCE) ? 2 : 4;
        next = interval;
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
            boolean spawned = drop(level, player, site.center.x, site.center.z);
            double angle = level.random.nextDouble() * (Math.PI * 2);
            for (int i = 1; i < drops; i++, angle += Math.PI * 2 / (drops - 1)) {
                double distance = radius * (.85 + .15 * level.random.nextDouble());
                spawned |= drop(level, player, site.center.x + Math.cos(angle) * distance, site.center.z + Math.sin(angle) * distance);
            }
            if (spawned) level.playSound(null, site.anchor, frost ? ModSounds.ICE_SPIKE_CAST.get() : SoundEvents.GHAST_SHOOT,
                    SoundSource.PLAYERS, 1, .95F + level.random.nextFloat() * .1F);
        } catch (RuntimeException ex) {
            next = lifetime + 1;
            LOG.warn("Stopped falling shower at {} in {}", site.anchor, dimension.location(), ex);
        }
    }

    private boolean drop(ServerLevel level, ServerPlayer player, double x, double z) {
        BlockPos base = BlockPos.containing(x, site.center.y, z);
        if (!GoetySchoolGlyphs.mayAffectBlock(level, player, base)) return false;
        // Search up from this landing column, not down from the sky: never create a projectile above an intervening roof.
        BlockPos.MutableBlockPos pos = base.mutable();
        int clear = 0;
        while (clear < HEADROOM && !level.isOutsideBuildHeight(pos) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getFluidState(pos).isEmpty()) {
            clear++;
            pos.move(Direction.UP);
        }
        if (clear < 4) return false;
        double y = base.getY() + clear - 1.25;
        if (!GoetySchoolGlyphs.mayAffectBlock(level, player, BlockPos.containing(x, y, z))) return false;
        Projectile projectile;
        if (frost) {
            IceSpike spike = new IceSpike(player, level);
            spike.setRain(true);
            spike.setPos(x, y, z);
            spike.shoot(0, -1, 0, ModSpells.BLIZZARD.defaultStats().getVelocity(), 0);
            projectile = spike;
        } else {
            Lavaball meteor = new Lavaball(level, x, y, z, 0, -1, 0);
            meteor.setOwner(player);
            meteor.setUpgraded(true);
            meteor.setDangerous(false); // Area augments widen the rain, not block destruction, fire or individual blasts.
            projectile = meteor;
        }
        var box = projectile.getBoundingBox();
        return level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && level.getWorldBorder().isWithinBounds(box) && level.noCollision(projectile, box) && level.addFreshEntity(projectile);
    }
}
