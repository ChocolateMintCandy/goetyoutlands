package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.ApiStatus;

import java.util.UUID;

/** A visual-only, vanilla-synced player attribute. Trackers (including late trackers) get the same timeline. */
@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TenShadowsWheelSync {
    public static final int DURATION = 13;
    public static final long PULSE_DOMAIN = 0x8658b49b645a8bc1L;
    private static final UUID REST = UUID.fromString("d1b67e45-526b-4ca9-b5f1-7a05e40a8a45");
    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(ForgeRegistries.ATTRIBUTES, goety_outlands.MOD_ID);
    public static final RegistryObject<Attribute> WHEEL = ATTRIBUTES.register("ten_shadows_wheel", () ->
            new RangedAttribute("attribute.name.goety_outlands.ten_shadows_wheel", 0, 0, Double.MAX_VALUE).setSyncable(true));

    private TenShadowsWheelSync() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        ATTRIBUTES.register(FMLJavaModLoadingContext.get().getModEventBus());
    }

    @SubscribeEvent
    public static void attach(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, WHEEL.get());
    }

    public static int restSteps(AttributeInstance attr) {
        var rest = attr.getModifier(REST);
        return rest == null ? 0 : (int)rest.getAmount();
    }

    public static void pulse(ServerPlayer player, long tick) {
        var attr = player.getAttribute(WHEEL.get());
        if (attr == null) return;
        int next = (restSteps(attr) + 1) % 8;
        attr.removeModifier(REST);
        attr.addTransientModifier(marker(REST, next));
        // Keep at most one pulse per tick of the clip. Hits between network updates must not overwrite each other.
        UUID id = new UUID(PULSE_DOMAIN, tick);
        int count = 1;
        for (var m : attr.getModifiers()) {
            UUID old = m.getId();
            if (old.getMostSignificantBits() != PULSE_DOMAIN) continue;
            if (old.equals(id)) count += (int)m.getAmount();
            else if (tick - old.getLeastSignificantBits() < DURATION) continue;
            attr.removeModifier(m);
        }
        attr.addTransientModifier(marker(id, count));
        // Only a new turn sounds; tracking the pose later or rendering an afterimage must stay silent.
        player.serverLevel().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                ModSounds.TEN_SHADOWS_WHEEL_TURN.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static AttributeModifier marker(UUID id, int count) {
        return new AttributeModifier(id, "Shadow wheel pose", count, AttributeModifier.Operation.ADDITION);
    }

    /** Expiring damage layers must not cut off a turn just earned by learning a phenomenon. */
    public static void clear(ServerPlayer player) {
        var attr = player.getAttribute(WHEEL.get());
        if (attr == null || attr.getModifier(REST) == null) return;
        long now = player.level().getGameTime();
        for (var m : attr.getModifiers(AttributeModifier.Operation.ADDITION)) {
            UUID id = m.getId();
            if (id.getMostSignificantBits() != PULSE_DOMAIN) continue;
            long age = now - id.getLeastSignificantBits();
            if (age >= 0 && age < DURATION) return;
        }
        discardPose(attr);
    }

    /** Unequipping or leaving ends the visual session even if there were no damage layers. */
    public static void discardPose(ServerPlayer player) {
        var attr = player.getAttribute(WHEEL.get());
        if (attr != null && attr.getModifier(REST) != null) discardPose(attr);
    }

    private static void discardPose(AttributeInstance attr) {
        for (var m : attr.getModifiers()) {
            if (REST.equals(m.getId()) || m.getId().getMostSignificantBits() == PULSE_DOMAIN) attr.removeModifier(m);
        }
    }
}
