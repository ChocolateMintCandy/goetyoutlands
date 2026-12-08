package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.goety_outlands;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.ApiStatus;

/** Replicates only the active motion/breath response, not the player's private study or FIFO. */
@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TenShadowsMotionSync {
    public static final int LIFT_MASK = 7, DRAG = 8, BREATH_SHIFT = 4;
    private static final UUID ACTIVE = UUID.fromString("689b28ea-9769-48a3-b660-7106e28e7d2e");
    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(ForgeRegistries.ATTRIBUTES, goety_outlands.MOD_ID);
    private static final RegistryObject<Attribute> MOTION = ATTRIBUTES.register("ten_shadows_motion", () ->
            new RangedAttribute("attribute.name.goety_outlands.ten_shadows_motion", 0, 0, 127).setSyncable(true));

    private TenShadowsMotionSync() {}
    @SubscribeEvent public static void construct(FMLConstructModEvent event) { ATTRIBUTES.register(FMLJavaModLoadingContext.get().getModEventBus()); }
    @SubscribeEvent public static void attach(EntityAttributeModificationEvent event) { event.add(EntityType.PLAYER, MOTION.get()); }

    public static int read(Player wearer) {
        var instance = wearer.getAttribute(MOTION.get());
        var marker = instance == null ? null : instance.getModifier(ACTIVE);
        return marker == null ? 0 : (int)marker.getAmount();
    }

    public static void publish(ServerPlayer owner, int code) {
        var instance = owner.getAttribute(MOTION.get());
        if (instance == null) return;
        var marker = instance.getModifier(ACTIVE);
        if ((marker == null ? 0 : (int)marker.getAmount()) == code) return;
        if (marker != null) instance.removeModifier(ACTIVE);
        if (code != 0) instance.addTransientModifier(new AttributeModifier(ACTIVE, "Shadow motion response", code, AttributeModifier.Operation.ADDITION));
    }
}
