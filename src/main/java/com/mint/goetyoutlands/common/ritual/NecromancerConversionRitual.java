package com.mint.goetyoutlands.common.ritual;

import com.Polarice3.Goety.common.blocks.entities.DarkAltarBlockEntity;
import com.Polarice3.Goety.common.crafting.RitualRecipe;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.NecromancerServant;
import com.Polarice3.Goety.common.ritual.Ritual;
import com.Polarice3.Goety.common.ritual.RitualRequirements;
import com.Polarice3.Goety.utils.MobUtil;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/** Goety owns selection, timing and pedestal costs. Only commit the conversion after server admission. */
public final class NecromancerConversionRitual extends Ritual {
    public NecromancerConversionRitual(RitualRecipe recipe) {
        super(recipe);
    }

    private boolean supportedResult() {
        EntityType<?> type = recipe.getEntityToConvertInto();
        return recipe.isConversion() && (type == ModEntities.ILLAGER_NECROMANCER_SERVANT.get()
                || (ModEntities.ARCHMAGE_NECROMANCER_SERVANT.isPresent() && type == ModEntities.ARCHMAGE_NECROMANCER_SERVANT.get()));
    }

    @Override
    public boolean isValid(Level world, BlockPos pos, DarkAltarBlockEntity altar, Player caster,
                           ItemStack activation, List<Ingredient> remaining) {
        // After reload the altar waits for its caster; never count ownerless mobs against a null player.
        return supportedResult() && super.isValid(world, pos, altar, caster, activation, remaining)
                && (caster == null || RitualRequirements.canSummon(world, caster, recipe.getEntityToConvertInto()));
    }

    @Override
    public void finish(Level world, BlockPos pos, DarkAltarBlockEntity altar, Player caster, ItemStack activation) {
        if (!(world instanceof ServerLevel level) || caster == null || !active(level, altar, caster, activation)) return;
        // DarkAltarBlockEntity finishes before refreshing its cached candidate. Never substitute another mob here.
        Mob source = altar.getConvertEntity;
        AABB area = new AABB(pos).inflate(RANGE);
        if (!supportedResult() || caster.isRemoved() || !caster.getUUID().equals(altar.castingPlayerId)
                || !recipe.getActivationItem().test(activation) || !eligible(level, area, source)) {
            fail(altar, caster);
            return;
        }
        EntityType<?> type = recipe.getEntityToConvertInto();
        if (!RitualRequirements.canSummon(level, caster, type)) {
            altar.stopRitual(false); // canSummon already sent the limit message.
            return;
        }

        NecromancerServant servant = admit(level, type, source, caster);
        // Join listeners can invalidate the altar or consume the same skeleton in a nested conversion.
        boolean current = active(level, altar, caster, activation);
        if (servant == null || !current || altar.getConvertEntity != source || !eligible(level, area, source)) {
            if (servant != null) servant.discard();
            if (current) fail(altar, caster);
            return;
        }

        ItemStack paid = activation.split(1);
        Entity vehicle = source.getVehicle();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = source.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                servant.setDropChance(slot, MobUtil.getEquipmentDropChance(source, slot));
                servant.setItemSlot(slot, stack.copyAndClear());
            }
        }
        source.discard();
        MainShadows.forgetOriginal(level, source.getUUID());
        servant.convertNewEquipment(source);
        if (vehicle != null && !vehicle.isRemoved()) servant.startRiding(vehicle, true);

        super.finish(level, pos, altar, caster, paid);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                1, 0, 0, 0, 0);
        servant.spawnAnim();
        if (caster instanceof ServerPlayer player) CriteriaTriggers.SUMMONED_ENTITY.trigger(player, servant);
    }

    private boolean active(ServerLevel level, DarkAltarBlockEntity altar, Player caster, ItemStack activation) {
        if (altar.isRemoved() || altar.getLevel() != level || altar.getCurrentRitualRecipe() != recipe
                || altar.castingPlayer != caster || activation.isEmpty()) return false;
        var inventory = altar.itemStackHandler.resolve().orElse(null);
        return inventory != null && inventory.getStackInSlot(0) == activation;
    }

    private boolean eligible(ServerLevel level, AABB area, @Nullable Mob source) {
        return source != null && source.isAlive() && !source.isSpectator() && source.level() == level
                && level.getEntity(source.getUUID()) == source && source.getType().is(recipe.getEntityToConvert())
                && area.intersects(source.getBoundingBox()) && !MainShadows.isAnyShadow(source);
    }

    @Nullable
    private static NecromancerServant admit(ServerLevel level, EntityType<?> type, Mob source, Player caster) {
        NecromancerServant servant = null;
        try {
            if (!(type.create(level) instanceof NecromancerServant created) || created.getType() != type) return null;
            servant = created;
            servant.copyPosition(source);
            servant.setBaby(source.isBaby());
            servant.setNoAi(source.isNoAi());
            if (source.hasCustomName()) {
                servant.setCustomName(source.getCustomName());
                servant.setCustomNameVisible(source.isCustomNameVisible());
            }
            servant.setInvulnerable(source.isInvulnerable());
            servant.setCanPickUpLoot(source.canPickUpLoot());
            MobUtil.summonTame(servant, caster);
            if (level.addFreshEntity(servant) && servant.isAlive() && level.getEntity(servant.getUUID()) == servant
                    && servant.getTrueOwner() == caster && !MainShadows.isAnyShadow(servant)) return servant;
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Could not convert {} to {} at the dark altar", source.getUUID(), type, ex);
        }
        if (servant != null && !servant.isRemoved() && (servant.isAddedToWorld() || level.getEntity(servant.getUUID()) == servant)) {
            servant.discard();
        }
        return null;
    }

    private static void fail(DarkAltarBlockEntity altar, Player caster) {
        caster.displayClientMessage(Component.translatable("info.goety.ritual.convert.fail"), true);
        // The false branch interrupts and ejects the central item without calling finish again.
        altar.stopRitual(false);
    }
}
