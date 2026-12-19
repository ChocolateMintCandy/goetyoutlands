package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.AnimalSummon;
import com.Polarice3.Goety.common.entities.ally.Snapper;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.wild.HuntingSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.MobUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonWolves;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public final class SchoolHunting {
    private static final String RECALL = "goety_outlands:recall_hunters";
    private static final EntityTypeTest<Entity, AnimalSummon> ANIMALS = EntityTypeTest.forClass(AnimalSummon.class);

    private SchoolHunting() {}

    @SubscribeEvent
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && GoetySchoolGlyphs.isAllowedCasterTool(event.context)
                && event.spell.getCastMethod() == MethodSelf.INSTANCE && GoetySchoolGlyphs.WILD.isEnabled()
                && GoetySchoolGlyphs.hasWildEffect(event.spell, EffectSummonWolves.INSTANCE)) {
            event.context.tag.putBoolean(RECALL, player.isShiftKeyDown() || player.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveHunt(EffectResolveEvent.Pre event) {
        EffectSummonWolves wolves = EffectSummonWolves.INSTANCE;
        if (event.resolveEffect != wolves || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !GoetySchoolGlyphs.isAllowedCasterTool(event.context) || !wolves.isRealPlayer(owner)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !GoetySchoolGlyphs.WILD.isEnabled() || !event.spellStats.hasBuff(GoetySchoolGlyphs.WILD)
                || !(ModSpells.HUNTING instanceof HuntingSpell hunt)) return;

        event.setCanceled(true); // The book already accounts for this segment; never recast the spell or charge souls.
        if (!owner.isAlive() || owner.serverLevel() != level) return;
        boolean recall = event.context.tag.getBoolean(RECALL);
        int limit = hunt.summonLimit();
        double seconds = wolves.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier();
        if (!recall && (limit <= 0 || !wolves.canSummon(owner) || wolves.GENERIC_INT.get() + seconds <= 0)) return;

        var species = hunt.summonPredicate(); // The same cap includes regular-wand hunters and their variants.
        List<AnimalSummon> owned = new ArrayList<>();
        level.getEntities(ANIMALS, a -> a.isAlive() && a.getTrueOwner() == owner && species.test(a)
                        && (recall || !MainShadows.isAnyShadow(a)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (AnimalSummon a : owned) {
                if (!(a instanceof Snapper) || owner.isUnderWater()) hunt.teleportServants(owner, a);
            }
            hunt.commonResultHit(level, owner);
        } else if (owned.size() < limit) {
            int life = (int) (MobUtil.getSummonLifespan(level) + 20.0 * seconds);
            if (life > 0) summon(level, owner, hunt, event.context.getCasterTool(), life);
        }
    }

    private static void summon(ServerLevel level, ServerPlayer owner, HuntingSpell hunt, ItemStack book, int life) {
        if (!BlockFinder.hasChunksAt(owner)) return;
        AnimalSummon wolf = ModEntityType.BLACK_WOLF.get().create(level);
        if (wolf == null) return;
        BlockPos pos = owner.isUnderWater() ? waterPosition(level, owner.blockPosition())
                : BlockFinder.SummonRadius(owner.blockPosition(), wolf, level);
        if (!available(level, pos)) return;
        AnimalSummon animal = hunterAt(level, pos, wolf);
        if (animal == null) return;
        animal.setTrueOwner(owner);
        animal.moveTo(pos, 0.0F, 0.0F);
        if (!(animal instanceof Snapper)) MobUtil.moveDownToGround(animal);
        if (!available(level, animal.blockPosition()) || !level.noCollision(animal)) return;
        animal.setLimitedLife(life);
        animal.setPersistenceRequired();
        ForgeEventFactory.onFinalizeSpawn(animal, level, level.getCurrentDifficultyAt(animal.blockPosition()),
                MobSpawnType.MOB_SUMMONED, null, null);
        hunt.SummonSap(owner, animal);
        hunt.setTarget(owner, animal);
        if (!level.addFreshEntity(animal)) return;
        hunt.uponSummon(level, owner, book, animal);
        hunt.summonAdvancement(owner, animal);
        summonDown(owner, hunt);
        hunt.playSound(level, owner, ModSounds.SUMMON_SPELL.get());
    }

    private static AnimalSummon hunterAt(ServerLevel level, BlockPos pos, AnimalSummon wolf) {
        // Ordinary Hunting focus precedence at the chosen spawn, without borrowing an offhand staff's school.
        if (level.isThundering() && level.canSeeSky(pos)) return ModEntityType.STORMHOUND.get().create(level);
        var biome = level.getBiome(pos);
        if (biome.is(Tags.Biomes.IS_MOUNTAIN)) return ModEntityType.TWILIGHT_GOAT.get().create(level);
        if (level.isWaterAt(pos)) return ModEntityType.SNAPPER.get().create(level);
        if (biome.value().coldEnoughToSnow(pos)) return ModEntityType.WINTER_WOLF.get().create(level);
        if (level.dimensionType().ultraWarm() || biome.is(BiomeTags.IS_NETHER)) return ModEntityType.HELLHOUND.get().create(level);
        return wolf;
    }

    private static BlockPos waterPosition(ServerLevel level, BlockPos origin) {
        // Goety's water probe walks cumulatively. Check each column before it can read an unloaded chunk.
        var pos = origin.mutable();
        for (int i = 0; i < 16; i++) {
            pos.move(level.random.nextIntBetweenInclusive(-5, 5), level.random.nextIntBetweenInclusive(-2, 2),
                    level.random.nextIntBetweenInclusive(-5, 5));
            if (available(level, pos) && BlockFinder.isEmptyBlock(level, pos, level.getBlockState(pos),
                    level.getFluidState(pos), ModEntityType.ZOMBIE_SERVANT.get(), true)) return pos.immutable();
        }
        return origin;
    }

    private static boolean available(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }

    private static void summonDown(ServerPlayer owner, HuntingSpell hunt) {
        if (!SpellConfig.SummonDown.get()) return;
        // The wand helper multiplies duration for an enchanted equipped focus; the book has no such focus.
        var effect = GoetyEffects.SUMMON_DOWN.get();
        var prior = owner.getEffect(effect);
        int amplifier = prior == null ? 0 : Math.min(4, prior.getAmplifier() + 1);
        if (prior != null) owner.removeEffectNoUpdate(effect);
        owner.addEffect(new MobEffectInstance(effect, hunt.SummonDownDuration(), amplifier, false, false, true));
    }
}
