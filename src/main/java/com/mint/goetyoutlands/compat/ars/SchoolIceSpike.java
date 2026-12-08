package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.entities.projectiles.IceSpike;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.spell.IContextAttachment;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.PlayerCaster;
import com.hollingsworth.arsnouveau.common.entity.EntityProjectileSpell;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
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

public final class SchoolIceSpike {
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "ice_spike_book");
    private static final ResourceLocation IMPACT = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "ice_spike_impact");
    private static final String PLAN = CAST.toString();
    private static final IContextAttachment LAUNCH = () -> CAST;

    private SchoolIceSpike() {}

    private static final class Strike implements IContextAttachment {
        final HitResult hit;
        final int index;
        @Nullable BookSpike spike;
        Strike(HitResult hit, int index, BookSpike spike) { this.hit = hit; this.index = index; this.spike = spike; }
        @Override public ResourceLocation id() { return IMPACT; }
    }

    private static int firstFreeze(Spell spell) {
        int i = GoetySchoolGlyphs.frostProjectileStart(spell);
        return GoetySchoolGlyphs.plainFrostFreeze(spell, i) ? i : -1;
    }

    @SubscribeEvent
    public static void rememberCast(SpellCastEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner && GoetySchoolGlyphs.rootPlayerBook(event.context, owner)
                && firstFreeze(event.spell) >= 0) event.context.attachments.put(CAST, LAUNCH);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getClass() == IceSpike.class && entity.getPersistentData().contains(PLAN, Tag.TAG_COMPOUND)) {
            // Goety's registered factory reads the disk entity. Restore only tagged book arrows, outside chunk loading.
            CompoundTag saved = entity.saveWithoutId(new CompoundTag());
            BlockPos pos = entity.blockPosition();
            event.setCanceled(true);
            var server = level.getServer();
            server.tell(new TickTask(server.getTickCount(), () -> {
                if (server.getLevel(level.dimension()) != level || !level.hasChunkAt(pos)) return;
                BookSpike spike = new BookSpike(level);
                spike.load(saved);
                CompoundTag plan = spike.getPersistentData().getCompound(PLAN);
                spike.until = plan.getLong("until");
                spike.spent = plan.getBoolean("spent");
                if (level.getGameTime() <= spike.until) level.addFreshEntity(spike);
            }));
            return;
        }
        if (event.loadedFromDisk() || entity.getClass() != EntityProjectileSpell.class) return;
        EntityProjectileSpell shot = (EntityProjectileSpell) entity;
        SpellResolver resolver = shot.spellResolver;
        if (resolver == null || !(shot.getOwner() instanceof ServerPlayer owner) || !GoetySchoolGlyphs.rootPlayerBook(resolver.spellContext, owner)
                || resolver.spellContext.getAttachment(CAST) != LAUNCH || firstFreeze(resolver.spell) < 0) return;

        BookSpike spike = new BookSpike(level);
        spike.moveTo(shot.getX(), shot.getY(), shot.getZ(), shot.getYRot(), shot.getXRot());
        spike.setOwner(owner);
        spike.setNoGravity(true);
        spike.setDeltaMovement(shot.getDeltaMovement());
        spike.until = level.getGameTime() + shot.getExpirationTime();
        shot.spellResolver = resolver.clone(); // Split creates distinct arrows but Ars supplies them the same resolver.
        shot.spellResolver.spellContext.attachments.remove(CAST);
        spike.carrier = shot;
        CompoundTag plan = new CompoundTag();
        plan.putLong("until", spike.until);
        plan.put("spell", resolver.spell.serialize());
        plan.put("book", resolver.spellContext.getCasterTool().save(new CompoundTag()));
        plan.put("flags", resolver.spellContext.tag.copy());
        spike.getPersistentData().put(PLAN, plan);
        event.setCanceled(true);
        level.addFreshEntity(spike);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveFreeze(EffectResolveEvent.Pre event) {
        if (event.resolveEffect != EffectFreeze.INSTANCE || !(event.world instanceof ServerLevel level) || event.context.getPreviousContext() != null) return;
        Strike strike = event.context.getAttachment(IMPACT);
        if (strike == null || strike.spike == null || strike.hit != event.rayTraceResult || strike.index != event.context.getCurrentIndex() - 1) return;
        BookSpike spike = strike.spike;
        strike.spike = null;
        event.setCanceled(true); // Never add vanilla slowness or transmute the struck wall as well.
        if (!(spike.getOwner() instanceof ServerPlayer owner) || owner != event.shooter || !owner.isAlive() || owner.serverLevel() != level) return;
        if (strike.hit instanceof BlockHitResult block && !GoetySchoolGlyphs.frostMayAffect(level, owner, block.getBlockPos())) return;
        spike.nativeHit(strike.hit);
    }

    private static final class BookSpike extends IceSpike {
        @Nullable private EntityProjectileSpell carrier;
        private long until;
        private boolean spent;

        BookSpike(ServerLevel level) { super(ModEntityType.ICE_SPIKE.get(), level); }

        @Override public void tick() {
            if (level().getGameTime() > until || (spent && !inGround)) { discard(); return; }
            Vec3 motion = getDeltaMovement();
            super.tick(); // Real arrow ray trace, ally filtering, embedding, melting and Forge impact decisions.
            if (!spent && !inGround && !isRemoved()) setDeltaMovement(motion); // Ars air speed, not an arrow's drag curve.
        }

        void nativeHit(HitResult hit) { super.onHit(hit); }

        @Override protected void onHit(HitResult hit) {
            if (spent || hit.getType() == HitResult.Type.MISS || !(level() instanceof ServerLevel level)) return;
            if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.serverLevel() != level) { discard(); return; }
            CompoundTag plan = getPersistentData().getCompound(PLAN);
            if (carrier == null) {
                Spell spell = Spell.fromTag(plan.getCompound("spell"));
                SpellContext context = new SpellContext(level, spell, owner, new PlayerCaster(owner), ItemStack.of(plan.getCompound("book")));
                context.tag = plan.getCompound("flags").copy();
                carrier = new EntityProjectileSpell(level, new SpellResolver(context));
            }
            if (!GoetySchoolGlyphs.rootPlayerBook(carrier.spellResolver.spellContext, owner)) { discard(); return; }
            carrier.setPos(position());
            carrier.setDeltaMovement(getDeltaMovement());
            if (MinecraftForge.EVENT_BUS.post(new SpellProjectileHitEvent(carrier, hit))) return;
            SpellResolver resolver = carrier.spellResolver;
            Strike strike = new Strike(hit, firstFreeze(resolver.spell), this);
            resolver.spellContext.attachments.put(IMPACT, strike);
            spent = true;
            plan.putBoolean("spent", true);
            plan.remove("book"); plan.remove("spell"); plan.remove("flags");
            try {
                resolver.onResolveEffect(level, hit); // A real hit resumes this arrow's book; it never calls castSpell or expendMana.
            } finally {
                strike.spike = null;
                resolver.spellContext.attachments.remove(IMPACT);
                carrier = null;
                if (inGround) setNoGravity(false);
                else if (!isRemoved()) discard();
            }
        }
    }
}
