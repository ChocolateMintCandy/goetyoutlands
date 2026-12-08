package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.projectiles.ModFireball;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.PlayerCaster;
import com.hollingsworth.arsnouveau.api.util.BlockUtil;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentDecelerate;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentSplit;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIgnite;
import com.hollingsworth.arsnouveau.common.spell.method.MethodProjectile;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;

public final class SchoolNetherFireball {
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "nether_fireball");
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "nether_fireball_impact");
    private static final String PLAN = CAST.toString();
    private static final int LIFETIME = 200; // ModFireball's native lifetime; loading must not renew it.

    private SchoolNetherFireball() {}

    private record Launch(boolean crouching) implements IContextAttachment {
        @Override public ResourceLocation id() { return CAST; }
    }

    // Set only while Ars is resolving one actual Goety collision; cloned child contexts cannot reuse it.
    private static final class Strike implements IContextAttachment {
        final int index;
        final HitResult hit;
        @Nullable BookFireball ball;
        Strike(int index, HitResult hit, BookFireball ball) { this.index = index; this.hit = hit; this.ball = ball; }
        @Override public ResourceLocation id() { return IMPACT; }
    }

    private static int firstIgnite(Spell spell) {
        if (spell.getCastMethod() != MethodProjectile.INSTANCE || !MethodProjectile.INSTANCE.isEnabled()
                || !EffectIgnite.INSTANCE.isEnabled() || !GoetySchoolGlyphs.NETHER.isEnabled()) return -1;
        int i = 1;
        while (i < spell.recipe.size() && spell.recipe.get(i) instanceof AbstractAugment aug) {
            if (!aug.isEnabled() || (aug != AugmentAccelerate.INSTANCE && aug != AugmentDecelerate.INSTANCE && aug != AugmentSplit.INSTANCE)) return -1;
            i++;
        }
        // Ignite augments such as Sensitive, Pierce or AOE need Ars's original block/target semantics.
        return i + 1 < spell.recipe.size() && spell.recipe.get(i) == EffectIgnite.INSTANCE
                && spell.recipe.get(i + 1) == GoetySchoolGlyphs.NETHER
                && (i + 2 == spell.recipe.size() || !(spell.recipe.get(i + 2) instanceof AbstractAugment)) ? i : -1;
    }

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && firstIgnite(event.spell) >= 0)
            event.context.attachments.put(CAST, new Launch(owner.isCrouching() || owner.isShiftKeyDown()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() == ModFireball.class && entity.getPersistentData().contains(PLAN, Tag.TAG_COMPOUND)) {
            // The disk factory is Goety's, not ours. Restore the same UUID/motion once, off the chunk-loading stack.
            CompoundTag saved = entity.saveWithoutId(new CompoundTag());
            BlockPos pos = entity.blockPosition();
            event.setCanceled(true);
            var server = level.getServer();
            server.tell(new TickTask(server.getTickCount(), () -> {
                if (server.getLevel(level.dimension()) != level || !level.hasChunkAt(pos)) return;
                BookFireball ball = new BookFireball(level);
                ball.load(saved);
                long left = ball.getPersistentData().getCompound(PLAN).getLong("until") - level.getGameTime();
                if (left <= 0 || left > LIFETIME) return;
                ball.tickCount = LIFETIME - (int) left;
                level.addFreshEntity(ball);
            }));
            return;
        }
        if (event.loadedFromDisk() || entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)) return;
        Launch launch = resolver.spellContext.getAttachment(CAST);
        if (launch == null || firstIgnite(resolver.spell) < 0) return;

        BookFireball ball = new BookFireball(level);
        ball.moveTo(shot.getX(), shot.getY(), shot.getZ(), shot.getYRot(), shot.getXRot());
        ball.setOwner(owner);
        ball.setDangerous(!launch.crouching());
        ball.setFlight(shot.getDeltaMovement()); // Each split already has its own Ars speed, spread and direction.
        shot.spellResolver = resolver.clone();
        shot.spellResolver.spellContext.attachments.remove(CAST);
        ball.carrier = shot;
        CompoundTag plan = new CompoundTag();
        plan.put("spell", resolver.spell.serialize());
        plan.put("tool", resolver.spellContext.getCasterTool().save(new CompoundTag()));
        plan.put("flags", resolver.spellContext.tag.copy());
        plan.putLong("until", level.getGameTime() + LIFETIME);
        ball.getPersistentData().put(PLAN, plan);
        event.setCanceled(true);
        level.addFreshEntity(ball);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveIgnite(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectIgnite.INSTANCE || !(event.world instanceof ServerLevel level)
                || event.context.getPreviousContext() != null) return;
        Strike strike = event.context.getAttachment(IMPACT);
        if (strike == null || strike.ball == null || strike.hit != event.rayTraceResult || strike.index != event.context.getCurrentIndex() - 1) return;
        BookFireball ball = strike.ball;
        strike.ball = null;
        event.setCanceled(true); // If another listener already vetoed Ignite, this handler never deals native damage.
        if (!(ball.getOwner() instanceof ServerPlayer owner) || owner != event.shooter || !owner.isAlive() || owner.serverLevel() != level) return;
        if (event.rayTraceResult instanceof BlockHitResult block) {
            // Goety also calls the struck block's projectile callback (e.g. campfires), not only the adjacent fire placement.
            BlockPos pos = block.getBlockPos();
            if (!mayHit(level, owner, pos) || !mayHit(level, owner, pos.relative(block.getDirection()))) return;
        }
        ball.nativeHit(event.rayTraceResult);
    }

    private static boolean mayHit(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.mayInteract(owner, pos)
                && BlockUtil.destroyRespectsClaim((Entity) owner, level, pos);
    }

    private static final class BookFireball extends ModFireball {
        @Nullable private EntityProjectileSpell carrier;
        BookFireball(ServerLevel level) { super(ModEntityType.MOD_FIREBALL.get(), level); }

        void setFlight(Vec3 motion) {
            setDeltaMovement(motion);
            // The native integrator uses (velocity + thrust) * drag. Preserve the book's air speed, not just its first tick.
            double thrust = 1.0 / getInertia() - 1.0;
            xPower = motion.x * thrust;
            yPower = motion.y * thrust;
            zPower = motion.z * thrust;
            hurtMarked = true;
        }

        void nativeHit(HitResult hit) { super.onHit(hit); }

        @Override protected void onHit(HitResult hit) {
            if (!(level() instanceof ServerLevel level) || hit.getType() == HitResult.Type.MISS) return;
            if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.serverLevel() != level) { discard(); return; }
            if (carrier == null) {
                CompoundTag plan = getPersistentData().getCompound(PLAN);
                Spell spell = Spell.fromTag(plan.getCompound("spell"));
                SpellContext context = new SpellContext(level, spell, owner, new PlayerCaster(owner), ItemStack.of(plan.getCompound("tool")));
                context.tag = plan.getCompound("flags").copy();
                carrier = new EntityProjectileSpell(level, new SpellResolver(context));
            }
            if (!GoetySchoolGlyphs.rootPlayerBook(carrier.spellResolver.spellContext, owner)) { discard(); return; }
            // Forward the real hit through Ars's original per-shot event/resolver. The carrier never enters or traces the world.
            carrier.setPos(position());
            carrier.setDeltaMovement(getDeltaMovement());
            if (MinecraftForge.EVENT_BUS.post(new SpellProjectileHitEvent(carrier, hit))) return;
            SpellResolver resolver = carrier.spellResolver;
            int index = firstIgnite(resolver.spell);
            Strike strike = new Strike(index, hit, this);
            resolver.spellContext.attachments.put(IMPACT, strike);
            try {
                resolver.onResolveEffect(level, hit); // Native hit at the marked Ignite, then Ars's suffix; never recast or rebill.
            } finally {
                strike.ball = null;
                resolver.spellContext.attachments.remove(IMPACT);
                carrier = null;
                if (!isRemoved()) discard();
            }
        }
    }
}
