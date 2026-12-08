package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.projectiles.MagicBolt;
import com.Polarice3.Goety.common.entities.projectiles.SoulBolt;
import com.Polarice3.Goety.common.entities.projectiles.SpellHurtingProjectile;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.PlayerCaster;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentExtendTime;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSplit;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarm;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHex;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

public final class SchoolProjectileBolts {
    private static final String SOUL_PLAN = "goety_outlands:soul_bolt_spell"; // Also used by soul bolts already saved in flight.
    private static final String MAGIC_PLAN = "goety_outlands:magic_bolt_spell";
    private static final double BASE_PROJECTILE_SPEED = 0.75;

    private SchoolProjectileBolts() {}

    @SubscribeEvent
    public static void onCast(SpellCastEvent event) {
        if (event.getWorld().isClientSide || !(event.getEntity() instanceof Player)) return;
        ItemStack book = event.context.getCasterTool();
        if (!(book.getItem() instanceof SpellBook)) return;
        Spell spell = event.spell;
        Conversion conversion = match(spell);
        if (conversion == null) return; // Leave other casts to Ars, including mana and effects.

        CompoundTag plan = new CompoundTag();
        plan.putInt("amplify", conversion.amplify());
        if (conversion.extendTime() != 0) plan.putInt("extend_time", conversion.extendTime());
        if (conversion.next() < spell.recipe.size()) {
            plan.putInt("next", conversion.next());
            plan.put("spell", spell.serialize());
            plan.put("book", book.save(new CompoundTag()));
        }
        event.context.tag.put(conversion.key(), plan);
    }

    private record Conversion(String key, int next, int amplify, int extendTime) {}

    // Consume only the marked first effect. A later effect must not select the projectile.
    @Nullable
    private static Conversion match(Spell spell) {
        List<AbstractSpellPart> parts = spell.recipe;
        if (spell.getCastMethod() != MethodProjectile.INSTANCE || !MethodProjectile.INSTANCE.isEnabled()) return null;
        int i = 1;
        while (i < parts.size() && parts.get(i) instanceof AbstractAugment a) {
            if (!a.isEnabled() || (a != AugmentAccelerate.INSTANCE && a != AugmentDecelerate.INSTANCE && a != AugmentSplit.INSTANCE)) return null;
            i++;
        }
        if (i >= parts.size()) return null;
        AbstractSpellPart effect = parts.get(i++);
        boolean magic = effect == EffectHex.INSTANCE;
        // Keep the original single-marker rule for Soul Bolt books.
        if (!magic && (effect != EffectHarm.INSTANCE || Collections.frequency(parts, GoetySchoolGlyphs.MAGIC) != 1)) return null;
        if (!effect.isEnabled()) return null;
        boolean marked = false;
        int amplify = 0, extendTime = 0;
        while (i < parts.size() && parts.get(i) instanceof AbstractAugment a) {
            if (!a.isEnabled()) return null;
            if (a == GoetySchoolGlyphs.MAGIC && !marked) marked = true;
            else if (a == AugmentAmplify.INSTANCE) amplify++;
            else if (magic && a == AugmentExtendTime.INSTANCE) extendTime++;
            else return null;
            i++;
        }
        return marked ? new Conversion(magic ? MAGIC_PLAN : SOUL_PLAN, i, amplify, extendTime) : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onProjectileSpawn(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk()
                || event.getEntity().getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell projectile = (EntityProjectileSpell) event.getEntity();
        SpellResolver resolver = projectile.spellResolver;
        if (resolver == null || !(projectile.getOwner() instanceof Player owner)) return;
        CompoundTag cast = resolver.spellContext.tag;
        boolean magic = cast.contains(MAGIC_PLAN);
        if (!magic && !cast.contains(SOUL_PLAN)) return;
        String key = magic ? MAGIC_PLAN : SOUL_PLAN;
        CompoundTag plan = cast.getCompound(key);

        // Ars has already computed velocity and spread for this individual split. Scale native thrust too.
        Vec3 v = projectile.getDeltaMovement();
        SpellHurtingProjectile bolt;
        if (magic) {
            MagicBolt magicBolt = new MagicBolt(level, projectile.getX(), projectile.getY(), projectile.getZ(), v.x, v.y, v.z);
            magicBolt.setExtraDuration(plan.getInt("extend_time")); // Goety applies this to both Cursed and MagicGround.
            bolt = magicBolt;
        } else {
            bolt = new SoulBolt(projectile.getX(), projectile.getY(), projectile.getZ(), v.x, v.y, v.z, level);
        }
        bolt.setOwner(owner);
        bolt.setDeltaMovement(v);
        double scale = v.length() / BASE_PROJECTILE_SPEED;
        bolt.xPower *= scale;
        bolt.yPower *= scale;
        bolt.zPower *= scale;
        bolt.setExtraDamage(plan.getInt("amplify"));
        if (plan.contains("spell")) {
            CompoundTag continuation = plan.copy();
            if (cast.size() > 1) {
                // Preserve cast-time flags (e.g. sneaking for a later decoy), not the launch instruction.
                CompoundTag flags = cast.copy();
                flags.remove(SOUL_PLAN);
                flags.remove(MAGIC_PLAN);
                continuation.put("context", flags);
            }
            bolt.getPersistentData().put(key, continuation);
        }
        event.setCanceled(true);
        level.addFreshEntity(bolt);
    }

    @Nullable
    private static String planKey(SpellHurtingProjectile bolt) {
        if (bolt instanceof SoulBolt) return SOUL_PLAN;
        return bolt instanceof MagicBolt ? MAGIC_PLAN : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof SpellHurtingProjectile bolt) || bolt.level().isClientSide
                || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT) return;
        String key = planKey(bolt);
        if (key == null || !bolt.getPersistentData().contains(key)) return;
        HitResult hit = event.getRayTraceResult();
        CompoundTag impact = new CompoundTag();
        if (hit instanceof EntityHitResult entityHit) {
            impact.putUUID("target", entityHit.getEntity().getUUID());
        } else if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            impact.putLong("block", blockHit.getBlockPos().asLong());
            impact.putInt("face", blockHit.getDirection().get3DDataValue());
            impact.putBoolean("inside", blockHit.isInside());
        } else return;
        impact.putDouble("x", hit.getLocation().x);
        impact.putDouble("y", hit.getLocation().y);
        impact.putDouble("z", hit.getLocation().z);
        impact.putLong("tick", bolt.level().getGameTime());
        bolt.getPersistentData().getCompound(key).put("impact", impact);
    }

    @SubscribeEvent
    public static void afterNativeHit(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof SpellHurtingProjectile bolt)
                || bolt.getRemovalReason() != Entity.RemovalReason.DISCARDED) return;
        String key = planKey(bolt);
        if (key == null || !bolt.getPersistentData().contains(key)) return;
        CompoundTag plan = bolt.getPersistentData().getCompound(key);
        bolt.getPersistentData().remove(key);
        if (!(bolt.getOwner() instanceof Player owner) || !plan.contains("impact")) return;
        // Goety discards the bolt after dealing damage. An unload or timeout must not run the suffix.
        CompoundTag impact = plan.getCompound("impact");
        if (impact.getLong("tick") != level.getGameTime()) return;
        Vec3 pos = new Vec3(impact.getDouble("x"), impact.getDouble("y"), impact.getDouble("z"));
        HitResult hit;
        if (impact.hasUUID("target")) {
            Entity target = level.getEntity(impact.getUUID("target"));
            if (target == null || target.isRemoved()) return;
            hit = new EntityHitResult(target, pos);
        } else {
            hit = new BlockHitResult(pos, Direction.from3DDataValue(impact.getInt("face")), BlockPos.of(impact.getLong("block")), impact.getBoolean("inside"));
        }
        Spell spell = Spell.fromTag(plan.getCompound("spell"));
        int next = plan.getInt("next");
        if (next <= 0 || next >= spell.recipe.size()) return;
        SpellContext context = new SpellContext(level, spell, owner, new PlayerCaster(owner), ItemStack.of(plan.getCompound("book")));
        if (plan.contains("context")) context.tag = plan.getCompound("context");
        context.setCurrentIndex(next);
        SpellResolver resolver = new SpellResolver(context);
        resolver.hitResult = hit;
        resolver.resume(level); // Never re-cast: each bolt resumes its own suffix without another charge.
    }
}
