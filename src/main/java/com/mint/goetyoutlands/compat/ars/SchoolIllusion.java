package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.Doppelganger;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.network.ModNetwork;
import com.Polarice3.Goety.common.network.server.SSetPlayerOwnerPacket;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.CuriosFinder;
import com.Polarice3.Goety.utils.MobUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonDecoy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

public final class SchoolIllusion {
    private static final String DISMISS = "goety_outlands:dismiss_illusions";
    private static final int GROUP_SIZE = 4;
    private static final int BASE_LIFETIME = 60 * 20;

    private SchoolIllusion() {}

    @SubscribeEvent
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.context.getCasterTool().getItem() instanceof SpellBook
                && event.spell.recipe.contains(EffectSummonDecoy.INSTANCE) && event.spell.recipe.contains(GoetySchoolGlyphs.MAGIC)) {
            // The player may release sneak before a delayed effect or a projectile lands.
            event.context.tag.putBoolean(DISMISS, player.isShiftKeyDown() || player.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveDecoy(EffectResolveEvent.Pre event) {
        EffectSummonDecoy decoy = EffectSummonDecoy.INSTANCE;
        if (event.resolveEffect != decoy || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.context.getCasterTool().getItem() instanceof SpellBook) || !GoetySchoolGlyphs.MAGIC.isEnabled()
                || !event.spellStats.hasBuff(GoetySchoolGlyphs.MAGIC)) return;

        event.setCanceled(true); // Skip this dummy only. Ars still resolves the suffix and accounts for the cast.
        if (!decoy.isRealPlayer(owner) || !owner.isAlive() || owner.serverLevel() != level) return;
        boolean dismiss = event.context.tag.getBoolean(DISMISS);
        if (!dismiss && !decoy.canSummon(owner)) return;
        List<? extends Doppelganger> previous = level.getEntities(ModEntityType.DOPPELGANGER.get(), twin -> owner.getUUID().equals(twin.getOwnerId()));
        if (dismiss) {
            previous.forEach(Doppelganger::dismiss);
            return;
        }

        HitResult hit = event.rayTraceResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS) return;
        BlockPos center = hit instanceof BlockHitResult block ? block.getBlockPos().relative(block.getDirection())
                : BlockPos.containing(decoy.safelyGetHitPos(hit));
        if (!canPlaceAt(level, center)) return;
        int lifetime = Math.max(1, (int) (BASE_LIFETIME + 20.0 * decoy.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier()));
        boolean upgraded = CuriosFinder.hasIllusionRobe(owner);
        boolean summoned = false;
        for (int i = 0; i < GROUP_SIZE; i++) {
            if (spawnTwin(level, owner, center, lifetime, upgraded)) summoned = true;
        }
        if (!summoned) return;
        // A split or repeated cast replaces the old group; a failed placement leaves it intact.
        previous.forEach(Doppelganger::dismiss);
        decoy.applySummoningSickness(owner, 1);
        level.playSound(null, center, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (upgraded) {
            owner.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, BASE_LIFETIME));
            LivingEntity target = ModSpells.ILLUSION.getTarget(owner);
            if (target != null) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 20 * 20));
        }
    }

    private static boolean spawnTwin(ServerLevel level, ServerPlayer owner, BlockPos center, int lifetime, boolean upgraded) {
        Doppelganger twin = ModEntityType.DOPPELGANGER.get().create(level);
        if (twin == null) return false;
        BlockPos spawn = BlockFinder.SummonRadius(center, twin, level);
        if (!canPlaceAt(level, spawn)) return false;
        twin.setPos(spawn.getCenter());
        MobUtil.moveDownToGround(twin);
        if (!level.noCollision(twin) || level.containsAnyLiquid(twin.getBoundingBox())) return false;
        twin.setTrueOwner(owner);
        twin.setLimitedLife(lifetime);
        twin.setPersistenceRequired();
        twin.setUpgraded(upgraded);
        ForgeEventFactory.onFinalizeSpawn(twin, level, level.getCurrentDifficultyAt(twin.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        if (!level.addFreshEntity(twin)) return false;
        ModNetwork.sendTo(owner, new SSetPlayerOwnerPacket(twin));
        level.sendParticles(ParticleTypes.POOF, twin.getX(), twin.getY(0.5), twin.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        return true;
    }

    private static boolean canPlaceAt(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }
}
