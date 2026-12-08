package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.ally.illager.raider.AllyIrk;
import com.Polarice3.Goety.common.entities.ally.illager.raider.AllyVex;
import com.Polarice3.Goety.common.entities.neutral.Minion;
import com.Polarice3.Goety.common.magic.ModSpells;
import com.Polarice3.Goety.common.magic.spells.VexSpell;
import com.Polarice3.Goety.utils.MobUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectSummonVex;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public final class SchoolVexing {
    private static final String DISMISS = "goety_outlands:dismiss_vexes";
    private static final int GROUP_SIZE = 3;
    private static final EntityTypeTest<Entity, AllyVex> VEXES = EntityTypeTest.forClass(AllyVex.class);
    private static final EntityTypeTest<Entity, Minion> MINIONS = EntityTypeTest.forClass(Minion.class);

    private SchoolVexing() {}

    @SubscribeEvent
    public static void rememberCastMode(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && event.context.getCasterTool().getItem() instanceof SpellBook
                && event.spell.getCastMethod() == MethodSelf.INSTANCE && event.spell.recipe.contains(EffectSummonVex.INSTANCE)
                && event.spell.recipe.contains(GoetySchoolGlyphs.ILL)) {
            // A delay must not turn a dismissal into a summon when the player releases sneak.
            event.context.tag.putBoolean(DISMISS, owner.isShiftKeyDown() || owner.isCrouching());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveVexes(EffectResolveEvent.Pre event) {
        EffectSummonVex glyph = EffectSummonVex.INSTANCE;
        if (event.resolveEffect != glyph || event.spell.getCastMethod() != MethodSelf.INSTANCE
                || !(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer owner)
                || !(event.context.getCasterTool().getItem() instanceof SpellBook) || !glyph.isRealPlayer(owner)
                || !(event.rayTraceResult instanceof EntityHitResult hit) || hit.getEntity() != owner
                || !GoetySchoolGlyphs.ILL.isEnabled() || !event.spellStats.hasBuff(GoetySchoolGlyphs.ILL)
                || !(ModSpells.VEXING instanceof VexSpell spell)) return;

        event.setCanceled(true); // Skip the Ars batch and its sickness, not the suffix or the book's mana charge.
        if (!owner.isAlive() || owner.serverLevel() != level) return;
        if (event.context.tag.getBoolean(DISMISS)) {
            dismiss(level, owner, spell);
            return;
        }
        if (!glyph.canSummon(owner)) return; // Honor existing Ars sickness without adding, clearing or refreshing it.

        int limit = spell.summonLimit();
        List<AllyVex> owned = new ArrayList<>();
        level.getEntities(VEXES, vex -> vex.isAlive() && vex.getTrueOwner() == owner, owned, limit);
        int count = Math.min(GROUP_SIZE, limit - owned.size());
        double extraTicks = 20.0 * glyph.EXTEND_TIME.get() * event.spellStats.getDurationMultiplier();
        boolean summoned = false;
        for (int i = 0; i < count; i++) {
            if (spawn(level, owner, spell, extraTicks)) summoned = true;
        }
        if (summoned) {
            // All successful servants use the previous Summon Down level; advance it once for the whole batch.
            spell.SummonDown(owner);
            spell.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
        }
    }

    private static boolean spawn(ServerLevel level, ServerPlayer owner, VexSpell spell, double extraTicks) {
        BlockPos pos = owner.blockPosition().offset(owner.getRandom().nextInt(5) - 2, 1, owner.getRandom().nextInt(5) - 2);
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return false;
        int lifetime = (int) (MobUtil.getSummonLifespan(level) + extraTicks);
        if (lifetime <= 0) return false;
        AllyVex vex = ModEntityType.VEX_SERVANT.get().create(level);
        if (vex == null) return false;
        vex.setTrueOwner(owner);
        vex.moveTo(pos, 0.0F, 0.0F);
        ForgeEventFactory.onFinalizeSpawn(vex, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
        vex.setBoundOrigin(pos);
        vex.setLimitedLife(lifetime);
        spell.SummonSap(owner, vex);
        spell.setTarget(owner, vex);
        if (!level.addFreshEntity(vex)) return false;
        spell.summonAdvancement(owner, vex);
        return true;
    }

    private static void dismiss(ServerLevel level, ServerPlayer owner, VexSpell spell) {
        // Goety counts direct owners for the cap but uses master owners when dismissing vexes and irks.
        for (Minion minion : level.getEntities(MINIONS, m -> (m instanceof AllyVex || m instanceof AllyIrk)
                && m.isAlive() && m.getMasterOwner() == owner)) {
            minion.kill();
            if (minion instanceof AllyIrk && !minion.isAlive()) owner.heal(2.0F);
        }
        level.sendParticles(ParticleTypes.POOF, owner.getX(), owner.getEyeY(), owner.getZ(), 10 + owner.getRandom().nextInt(35), 0, 0, 0, 0);
        spell.playSound(level, owner, SoundEvents.EVOKER_CAST_SPELL);
    }
}
