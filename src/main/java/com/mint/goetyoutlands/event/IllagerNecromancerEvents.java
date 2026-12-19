package com.mint.goetyoutlands.event;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.NecromancerServant;
import com.Polarice3.Goety.common.entities.ally.undead.skeleton.SkeletonServant;
import com.Polarice3.Goety.common.entities.projectiles.ViciousPike;
import com.Polarice3.Goety.common.items.ServantSpawnEggItem;
import com.Polarice3.Goety.common.items.revive.SoulJar;
import com.Polarice3.Goety.common.ritual.RitualRequirements;
import com.Polarice3.Goety.init.ModSounds;
import com.Polarice3.Goety.init.ModTags;
import com.Polarice3.Goety.utils.SEHelper;
import com.Polarice3.Goety.utils.ServerParticleUtil;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.common.entity.IllagerNecromancerServant;
import com.mint.goetyoutlands.common.shadow.MainShadows;
import com.mint.goetyoutlands.goety_outlands;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class IllagerNecromancerEvents {
    private static final String PIKE_BONUS = "goety_outlands:necro_pike_bonus";

    private IllagerNecromancerEvents() { }

    @SubscribeEvent
    public static void onPikeSpawn(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof ViciousPike pike) || event.getLevel().isClientSide || event.loadedFromDisk()) return;
        if (pike.getOwner() instanceof IllagerNecromancerServant caster) {
            // Goety gives a tooth's pikes the caster, but does not pass along its damage bonus or save the owner's UUID.
            pike.setOwner(caster);
            pike.getPersistentData().putInt(PIKE_BONUS, caster.getNecroLevel());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPikeDamage(LivingHurtEvent event) {
        if (event.getSource().getDirectEntity() instanceof ViciousPike pike && !pike.level().isClientSide
                && pike.getOwner() instanceof IllagerNecromancerServant) {
            event.setAmount(event.getAmount() + pike.getPersistentData().getInt(PIKE_BONUS));
        }
    }

    private static EntityType<?> bindingType(PlayerInteractEvent event) {
        ItemStack stack = event.getItemStack();
        if (event.getLevel().isClientSide || !event.getEntity().isCrouching()
                || !(stack.getItem() instanceof ServantSpawnEggItem egg)) return null;
        EntityType<?> type = egg.getType(stack.getTag());
        if (type == ModEntities.ILLAGER_NECROMANCER_SERVANT.get()) return type;
        if (!goety_outlands.hasArsNouveau()) return null;
        return type == ModEntities.ARCHMAGE_NECROMANCER_SERVANT.get() || type == ModEntities.WILDEN_CHIMERA_SERVANT.get() ? type : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEggUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        EntityType<?> type = bindingType(event);
        if (type != null && !event.getLevel().getBlockState(event.getPos()).is(Blocks.SPAWNER)
                && !RitualRequirements.canSummon(event.getLevel(), event.getEntity(), type)) {
            event.setUseItem(Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEggUseOnFluid(PlayerInteractEvent.RightClickItem event) {
        EntityType<?> type = bindingType(event);
        if (type == null) return;
        Player player = event.getEntity();
        Vec3 eye = player.getEyePosition();
        double reach = player.getAttributeValue(ForgeMod.BLOCK_REACH.get()) + 0.5D;
        BlockHitResult hit = event.getLevel().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(reach)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
        if (hit.getType() == HitResult.Type.BLOCK && event.getLevel().getBlockState(hit.getBlockPos()).getBlock() instanceof LiquidBlock
                && !RitualRequirements.canSummon(event.getLevel(), player, type)) {
            finish(event, InteractionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJarRevival(PlayerInteractEvent.EntityInteract event) {
        ItemStack jar = event.getItemStack();
        if (!(jar.getItem() instanceof SoulJar)) return;
        CompoundTag saved = jar.getTagElement("entity");
        if (saved == null) return;
        String id = saved.getString("entity");
        String savedId = saved.getString("id");
        boolean archmage = ModEntities.ARCHMAGE_NECROMANCER_SERVANT_ID.equals(id)
                || ModEntities.ARCHMAGE_NECROMANCER_SERVANT_ID.equals(savedId);
        String illagerId = ModEntities.ILLAGER_NECROMANCER_SERVANT.getId().toString();
        if (!archmage && !illagerId.equals(id) && !illagerId.equals(savedId)) return;

        // Goety uses "entity" to load the soul, but variant flags can redirect its sacrifice to another species.
        boolean conflictingType = (saved.contains("id") && !id.equals(savedId))
                || SoulJar.isCairn(jar) || SoulJar.isMossy(jar) || SoulJar.isDrowned(jar) || SoulJar.isWither(jar);
        boolean missingArs = archmage && !goety_outlands.hasArsNouveau();
        Entity target = event.getTarget();
        if (!missingArs && !conflictingType && !isRegularRevivalTarget(target)) {
            // Goety spends the jar before checking the rank. Leave leads and useful feedings to the normal interaction.
            if (target instanceof NecromancerServant servant && servant.isAlive() && servant.getNecroLevel() >= 2
                    && servant.getHealth() >= servant.getMaxHealth() && id.equals(EntityType.getKey(servant.getType()).toString())
                    && servant.getLeashHolder() != event.getEntity() && servant.getTrueOwner() == event.getEntity()) {
                finish(event, event.getLevel().isClientSide ? InteractionResult.CONSUME : InteractionResult.FAIL);
            }
            return;
        }

        // A rejected revival must never fall through to Goety's ordinary jar or a second hand on the client.
        finish(event, event.getLevel().isClientSide ? InteractionResult.CONSUME : InteractionResult.FAIL);
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getEntity();
        if (missingArs) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.soul_jar.requires_ars"), true);
            return;
        }
        if (conflictingType || (archmage && !ModEntities.ARCHMAGE_NECROMANCER_SERVANT.isPresent())
                || !saved.hasUUID("UUID") || !saved.hasUUID("Owner")) {
            revivalFailed(player);
            return;
        }
        if (!(target instanceof LivingEntity) || target instanceof Player || !target.isAlive() || target.level() != level
                || level.getEntity(target.getUUID()) != target || MainShadows.isAnyShadow(target) || !isOwnedByWandRule(target, player)) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.soul_jar.invalid_target"), true);
            return;
        }
        if (!player.getUUID().equals(saved.getUUID("Owner"))) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.soul_jar.not_owner"), true);
            return;
        }
        UUID original = saved.getUUID("UUID");
        for (ServerLevel dimension : level.getServer().getAllLevels()) {
            if (dimension.getEntity(original) != null) {
                player.displayClientMessage(Component.translatable("item.goety_outlands.soul_jar.already_present"), true);
                return;
            }
        }

        Entity restored;
        try {
            // Entity.load can retain references to nested tags. Never expose the original jar to a failed attempt.
            restored = SoulJar.getSummon(jar.copy(), level);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("Could not read necromancer {} from soul jar", original, ex);
            revivalFailed(player);
            return;
        }
        EntityType<?> expected = archmage ? ModEntities.ARCHMAGE_NECROMANCER_SERVANT.get() : ModEntities.ILLAGER_NECROMANCER_SERVANT.get();
        if (!(restored instanceof NecromancerServant servant) || servant.getType() != expected
                || !original.equals(servant.getUUID()) || servant.getTrueOwner() != player || MainShadows.isAnyShadow(servant)) {
            revivalFailed(player);
            return;
        }
        if (!RitualRequirements.canSummon(level, player, expected)) return;
        servant.setHealth(servant.getMaxHealth());
        servant.setPos(target.position());
        if (!hasRevivalSpace(level, target, servant)) {
            player.displayClientMessage(Component.translatable("item.goety_outlands.soul_jar.no_space"), true);
            return;
        }
        servant.lookAt(EntityAnchorArgument.Anchor.EYES, player.position());
        if (!servant.isAlive() || !level.addFreshEntity(servant) || servant.isRemoved()) {
            revivalFailed(player);
            return;
        }

        target.discard();
        MainShadows.forgetOriginal(level, target.getUUID());
        SEHelper.addCooldown(player, jar.getItem(), 100);
        if (!player.getAbilities().instabuild) jar.shrink(1);
        event.setCancellationResult(InteractionResult.SUCCESS);
        player.swing(event.getHand());
        servant.spawnAnim();
        for (int i = 0; i < 8; ++i) {
            ServerParticleUtil.addParticlesAroundSelf(level, ParticleTypes.SCULK_SOUL, servant);
            ServerParticleUtil.addParticlesAroundSelf(level, ParticleTypes.POOF, servant);
        }
        servant.playSound(SoundEvents.GENERIC_EXPLODE, 1.0F, 0.5F);
        servant.playSound(ModSounds.NECROMANCER_LAUGH.get(), 2.0F, 0.5F);
    }

    private static boolean hasRevivalSpace(ServerLevel level, Entity target, NecromancerServant servant) {
        // Test the restored rank's full box, not the smaller sacrifice. WorldBorder.isWithinBounds only tests overlap.
        var box = servant.getBoundingBox();
        var border = level.getWorldBorder();
        return box.minY >= level.getMinBuildHeight() && box.maxY <= level.getMaxBuildHeight()
                && box.minX >= border.getMinX() && box.maxX <= border.getMaxX()
                && box.minZ >= border.getMinZ() && box.maxZ <= border.getMaxZ()
                && level.hasChunksAt(Mth.floor(box.minX), Mth.floor(box.minZ),
                        Mth.floor(Math.nextDown(box.maxX)), Mth.floor(Math.nextDown(box.maxZ)))
                && level.noCollision(target, box);
    }

    private static void revivalFailed(Player player) {
        player.displayClientMessage(Component.translatable("item.goety_outlands.soul_jar.failed"), true);
    }

    private static boolean isRegularRevivalTarget(Entity target) {
        return target instanceof Skeleton || target instanceof SkeletonServant || target.getType().is(ModTags.EntityTypes.REGULAR_CONVERT);
    }

    private static boolean isOwnedByWandRule(Entity target, Player player) {
        if (!(target instanceof IOwned owned)) return true;
        LivingEntity owner = owned.getTrueOwner();
        return owner == player || (owner instanceof IOwned parent && parent.getTrueOwner() == player);
    }

    private static void finish(PlayerInteractEvent event, InteractionResult result) {
        event.setCancellationResult(result);
        event.setCanceled(true);
    }
}
