package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.api.entities.ally.IServant;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.common.data.ShadowRosterData;
import com.mint.goetyoutlands.common.menu.ShadowRosterMenu;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID)
public final class ShadowBinding {
    private static final double REACH = 6.0;
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(.26F, .26F, .28F), .65F);
    private ShadowBinding() {}

    public static boolean available(Player player) {
        return player.isAlive() && !player.isSpectator()
                && player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.TEN_SHADOWS_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.TEN_SHADOWS_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.TEN_SHADOWS_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.TEN_SHADOWS_BOOTS.get());
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(goety_outlands.MOD_ID)
                .then(Commands.literal("shadow").requires(s -> s.getEntity() instanceof ServerPlayer)
                        .then(Commands.literal("bind").executes(c -> bind(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("roster").executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            if (!available(player)) return 0;
                            ShadowRosterMenu.open(player, 0);
                            return 1;
                        }))));
    }

    private static int bind(ServerPlayer player) {
        if (!available(player)) return 0;
        Vec3 eye = player.getEyePosition();
        HitResult block = player.pick(REACH, 1.0F, false);
        Vec3 end = block.getLocation();
        double limit = block.getType() == HitResult.Type.MISS ? Math.nextUp(REACH * REACH) : eye.distanceToSqr(end);
        // Pick the first *visible entity*, not the first eligible servant behind another mob or a wall.
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end,
                player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0),
                e -> e.isAlive() && e.isPickable() && !e.isSpectator(), limit);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity living) || !(living instanceof IServant servant)
                || MainShadows.isAnyShadow(living)) {
            player.displayClientMessage(Component.translatable("shadow.goety_outlands.aim"), true);
            return 0;
        }
        if (!player.getUUID().equals(servant.getOwnerId()) && servant.getMasterOwner() != player) {
            player.displayClientMessage(Component.translatable("shadow.goety_outlands.not_yours"), true);
            return 0;
        }
        boolean added = ShadowRosterData.get(player.serverLevel()).add(player.getUUID(), living);
        player.displayClientMessage(Component.translatable(added ? "shadow.goety_outlands.bound" : "shadow.goety_outlands.already", living.getName()), true);
        if (!added) return 0;
        double radius = Math.min(1.6, Math.max(.35, living.getBbWidth() * .6));
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            player.serverLevel().sendParticles(player, DUST, false, living.getX() + radius * Math.cos(angle),
                    living.getY() + .08, living.getZ() + radius * Math.sin(angle), 1, 0, 0, 0, 0);
        }
        return 1;
    }
}
