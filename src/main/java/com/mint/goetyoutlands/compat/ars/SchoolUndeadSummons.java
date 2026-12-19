package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.Summoned;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.AbstractSkeletonServant;
import com.Polarice3.Goety.common.entities.neutral.DrownedNecromancer;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.SummonSpell;
import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.BlockFinder;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.SoundUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSplit;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonUndead;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public final class SchoolUndeadSummons {
    private static final String RECALL = "goety_outlands:recall_undead";
    private static final EntityTypeTest<Entity, Summoned> SERVANTS = EntityTypeTest.forClass(Summoned.class);

    private SchoolUndeadSummons() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.spell.getCastMethod() == MethodSelf.INSTANCE && event.getEntity() instanceof ServerPlayer owner
                && GoetySchoolGlyphs.NECROMANCY.isEnabled() && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && GoetySchoolGlyphs.hasNecromancyEffect(event.spell, EffectSummonUndead.INSTANCE, null)) {
            event.context.tag.putBoolean(RECALL, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveSummon(EffectResolveEvent.Pre event) {
        var glyph = EffectSummonUndead.INSTANCE;
        if (event.resolveEffect != glyph || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !GoetySchoolGlyphs.NECROMANCY.isEnabled() || !GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                || !event.context.tag.contains(RECALL)) return;
        int index = event.context.getCurrentIndex() - 1;
        if (!GoetySchoolGlyphs.necromancyAt(event.spell, index, glyph, null)) return;
        boolean bones = event.spell.getBuffsAtIndex(index, owner, AugmentPierce.INSTANCE) > 0;
        if (!((bones ? ModSpells.OSSEOUS : ModSpells.ROTTING) instanceof SummonSpell spell)) return;

        event.setCanceled(true);
        if (!owner.isAlive() || owner.serverLevel() != level) return;
        boolean recall = event.context.tag.getBoolean(RECALL);
        int limit = spell.summonLimit();
        int extraLife = (int) (20.0 * glyph.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier());
        if (!recall && (limit <= 0 || !glyph.canSummon(owner) || 20.0 * glyph.GENERIC_INT.get() + extraLife <= 0)) return;

        var species = spell.summonPredicate();
        List<Summoned> owned = new ArrayList<>();
        // The drowned necromancer counts as skeletal but the ordinary zombie focus, not the skeleton focus, recalls it.
        level.getEntities(SERVANTS, mob -> mob.isAlive() && mob.getTrueOwner() == owner
                        && (recall && mob instanceof DrownedNecromancer ? !bones : species.test(mob))
                        && (recall || !MainShadows.isAnyShadow(mob)),
                owned, recall ? Integer.MAX_VALUE : limit);
        if (recall) {
            for (Summoned mob : owned) spell.teleportServants(owner, mob);
            spell.commonResultHit(level, owner);
            return;
        }

        int count = Math.min(limit - owned.size(), 1 + event.spell.getBuffsAtIndex(index, owner, AugmentSplit.INSTANCE));
        if (count <= 0 || !BlockFinder.hasChunksAt(owner)) return;
        int potency = Math.max(0, (int) event.spellStats.getAmpMultiplier());
        boolean joined = false;
        for (int i = 0; i < count; i++) {
            int life = MobUtil.getSummonLifespan(level) + extraLife;
            if (life > 0 && summon(level, owner, spell, event.context.getCasterTool(), bones, potency, life)) joined = true;
        }
        if (joined) {
            // Apply the old penalty to every new servant before advancing the owner's stack once for the whole batch.
            summonDown(owner, spell);
            SoundUtil.playNecromancerSummon(owner);
        }
    }

    private static boolean summon(ServerLevel level, ServerPlayer owner, SummonSpell spell, ItemStack book,
                                  boolean bones, int potency, int life) {
        Summoned mob = bones ? ModEntityType.SKELETON_SERVANT.get().create(level) : ModEntityType.ZOMBIE_SERVANT.get().create(level);
        if (mob == null) return false;
        BlockPos pos = owner.isUnderWater() ? waterPosition(level, owner.blockPosition())
                : BlockFinder.SummonRadius(owner.blockPosition(), mob, level);
        if (!available(level, pos)) return false;
        var type = mob.getVariant(owner, level, pos);
        if (type != null && type != mob.getType()) {
            if (!(type.create(level) instanceof Summoned variant)) return false;
            mob = variant;
        }
        mob.setTrueOwner(owner);
        mob.moveTo(pos, 0.0F, 0.0F);
        if (mob.getType() != ModEntityType.DROWNED_SERVANT.get() && mob.getType() != ModEntityType.SUNKEN_SKELETON_SERVANT.get()) {
            MobUtil.moveDownToGround(mob);
        }
        if (!available(level, mob.blockPosition()) || !level.noCollision(mob)) return false;
        mob.setPersistenceRequired();
        mob.setLimitedLife(life);
        if (mob instanceof AbstractSkeletonServant skeleton) skeleton.setArrowPower(potency);
        ForgeEventFactory.onFinalizeSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        spell.buffSummon(owner, mob, potency);
        spell.SummonSap(owner, mob);
        spell.setTarget(owner, mob);
        if (!level.addFreshEntity(mob)) return false;
        spell.uponSummon(level, owner, book, mob);
        spell.summonAdvancement(owner, mob);
        return true;
    }

    private static BlockPos waterPosition(ServerLevel level, BlockPos origin) {
        // The ordinary water search walks cumulatively; don't read an unloaded column on a later step.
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

    private static void summonDown(ServerPlayer owner, SummonSpell spell) {
        if (!SpellConfig.SummonDown.get()) return;
        // The wand helper checks for an enchanted focus even in the other hand. A book has no such bonus.
        var effect = GoetyEffects.SUMMON_DOWN.get();
        var prior = owner.getEffect(effect);
        int amplifier = prior == null ? 0 : Math.min(4, prior.getAmplifier() + 1);
        if (prior != null) owner.removeEffectNoUpdate(effect);
        owner.addEffect(new MobEffectInstance(effect, spell.SummonDownDuration(), amplifier, false, false, true));
    }
}
