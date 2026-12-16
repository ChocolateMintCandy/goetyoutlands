package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.ScatterMine;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.event.SpellResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.RuneCaster;
import com.hollingsworth.arsnouveau.common.block.RuneBlock;
import com.hollingsworth.arsnouveau.common.block.tile.RuneTile;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDampen;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRune;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.UUID;

/**
 * Geomancy-school rune mine linkage (symmetric with SchoolBioMine):
 * - Scatter Mine: Touch / Projectile -> Rune -> [Delay] -> Explosion + GEOMANCY
 */
public final class SchoolScatterMine {
    private static final String PLACING = goety_outlands.MOD_ID + ":placing_scatter_rune";
    private static final String BOOK_RUNE = goety_outlands.MOD_ID + ":scatter_mine_rune";
    private static final ResourceLocation STEP = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "scatter_mine_step");

    private SchoolScatterMine() {}

    private static int scatterPayload(Spell spell, int from) {
        for (int i = from; i < spell.recipe.size(); i++) {
            var part = spell.recipe.get(i);
            if (part instanceof AbstractAugment || part == EffectDelay.INSTANCE) continue;
            if (part == EffectExplosion.INSTANCE) {
                for (int j = i + 1; j < spell.recipe.size() && spell.recipe.get(j) instanceof AbstractAugment; j++) {
                    if (spell.recipe.get(j) == GoetySchoolGlyphs.GEOMANCY) return i;
                }
            }
            break;
        }
        return -1;
    }

    private static boolean hasScatterPair(Spell spell) {
        for (int i = 1; i < spell.recipe.size(); i++) {
            if (spell.recipe.get(i) == EffectRune.INSTANCE && scatterPayload(spell, i + 1) >= 0) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void isolateImpact(SpellProjectileHitEvent event) {
        var shot = event.getProjectile();
        var resolver = shot.spellResolver;
        if (shot.getClass() != EntityProjectileSpell.class || resolver == null || !(shot.getOwner() instanceof ServerPlayer owner)
                || resolver.spell.getCastMethod() != MethodProjectile.INSTANCE
                || !GoetySchoolGlyphs.GEOMANCY.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)
                || event.getHitResult().getType() == HitResult.Type.MISS
                || !hasScatterPair(resolver.spell)) return;
        shot.spellResolver = resolver.clone();
        shot.spellResolver.spellContext.delay(null);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforePlacement(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectRune.INSTANCE || !(event.world instanceof ServerLevel level)
                || !(event.shooter instanceof ServerPlayer owner) || !GoetySchoolGlyphs.GEOMANCY.isEnabled()
                || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)) return;
        event.context.tag.remove(PLACING);
        var method = event.spell.getCastMethod();
        if ((method != MethodTouch.INSTANCE && method != MethodProjectile.INSTANCE)
                || !(event.rayTraceResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || scatterPayload(event.spell, event.context.getCurrentIndex()) < 0) return;
        BlockPos pos = hit.isInside() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
        if (level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getBlockState(pos).canBeReplaced()
                && !(level.getBlockEntity(pos) instanceof RuneTile)) {
            event.context.tag.putLong(PLACING, pos.asLong());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterPlacement(EffectResolveEvent.Post event) {
        if (event.resolveEffect != EffectRune.INSTANCE || !event.context.tag.contains(PLACING)
                || !(event.world instanceof ServerLevel level)) return;
        BlockPos pos = BlockPos.of(event.context.tag.getLong(PLACING));
        event.context.tag.remove(PLACING);
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof RuneTile rune) || !rune.isTemporary
                || !event.shooter.getUUID().equals(rune.uuid) || rune.spell.getCastMethod() != MethodTouch.INSTANCE
                || scatterPayload(rune.spell, 1) < 0) return;
        CompoundTag proof = new CompoundTag();
        proof.putUUID("owner", rune.uuid);
        proof.putLong("pos", pos.asLong());
        proof.putString("dimension", level.dimension().location().toString());
        proof.put("recipe", rune.spell.serialize().getCompound("recipe"));
        rune.getPersistentData().put(BOOK_RUNE, proof);
        rune.setChanged();
    }

    private record Step(UUID owner, UUID entrant, Vec3 origin, int index) implements IContextAttachment {
        @Override public ResourceLocation id() { return STEP; }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberStep(SpellResolveEvent.Pre event) {
        if (!(event.context.getCaster() instanceof RuneCaster caster) || !(caster.getTile() instanceof RuneTile rune)
                || !rune.isTemporary || rune.isRemoved() || event.context.getCurrentIndex() != 0 || event.context.getPreviousContext() != null
                || rune.spell != event.spell || !(event.world instanceof ServerLevel level) || rune.getLevel() != level
                || !(event.rayTraceResult instanceof EntityHitResult hit) || rune.touchedEntity != hit.getEntity()
                || !rune.getPersistentData().contains(BOOK_RUNE) || !GoetySchoolGlyphs.GEOMANCY.isEnabled()) return;
        BlockPos pos = rune.getBlockPos();
        CompoundTag proof = rune.getPersistentData().getCompound(BOOK_RUNE);
        if (!proof.hasUUID("owner") || !proof.getUUID("owner").equals(rune.uuid) || proof.getLong("pos") != pos.asLong()
                || !proof.getString("dimension").equals(level.dimension().location().toString())
                || !proof.getCompound("recipe").equals(rune.spell.serialize().getCompound("recipe"))) return;
        int index = scatterPayload(event.spell, 1);
        if (index < 0) return;
        Vec3 origin = Vec3.atCenterOf(pos).relative(rune.getBlockState().getValue(RuneBlock.FACING), -0.5);
        event.context.attachments.put(STEP, new Step(rune.uuid, hit.getEntity().getUUID(), origin, index));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveExplosion(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectExplosion.INSTANCE || !(event.world instanceof ServerLevel level)
                || event.context.getPreviousContext() != null || !GoetySchoolGlyphs.GEOMANCY.isEnabled()
                || !event.spellStats.hasBuff(GoetySchoolGlyphs.GEOMANCY) || !(event.rayTraceResult instanceof EntityHitResult hit)) return;
        Step step = event.context.getAttachment(STEP);
        if (step == null || step.index != event.context.getCurrentIndex() - 1 || !step.entrant.equals(hit.getEntity().getUUID())) return;
        event.context.attachments.remove(STEP);
        event.setCanceled(true); // Never fall back to a terrain explosion.
        BlockPos pos = BlockPos.containing(step.origin);
        if (!(level.getPlayerByUUID(step.owner) instanceof ServerPlayer owner) || !owner.isAlive()
                || !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return;
        var stats = event.spellStats;
        double amp = stats.getAmpMultiplier();
        double extraRadius = Math.max(-0.5D, stats.getAoeMultiplier() * 0.5D + amp * 0.25D
                - 0.25D * stats.getBuffCount(AugmentDampen.INSTANCE));
        ScatterMine mine = new ScatterMine(level, owner, step.origin);
        mine.setIsSpell();
        mine.setExtraDamage((float) amp);
        mine.setExtraRadius((float) extraRadius);
        if (level.addFreshEntity(mine)) mine.trigger();
    }
}
