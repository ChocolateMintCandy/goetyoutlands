package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, goety_outlands.MOD_ID);
    public static final RegistryObject<SoundEvent> LASER = chimera("laser", 48);
    public static final RegistryObject<SoundEvent> MACHINE_GUN = chimera("machine_gun", 48);
    public static final RegistryObject<SoundEvent> ENERGY_SHOT = chimera("energy_shot", 48);
    public static final RegistryObject<SoundEvent> MISSILE_LAUNCH = chimera("missile_launch", 48);
    public static final RegistryObject<SoundEvent> MISSILE_IMPACT = chimera("missile_impact", 48);
    public static final RegistryObject<SoundEvent> QUAD_FLAME = chimera("quad_flame", 48);
    public static final RegistryObject<SoundEvent> QUAD_IMPACT = chimera("quad_impact", 48);
    public static final RegistryObject<SoundEvent> ARM_IMPACT = chimera("arm_impact", 48);
    public static final RegistryObject<SoundEvent> ARM_IMPALE = chimera("arm_impale", 32);
    public static final RegistryObject<SoundEvent> STEP = chimera("step", 32);

    private static final String WHEEL_TURN_ID = "ten_shadows.wheel_turn";
    public static final RegistryObject<SoundEvent> TEN_SHADOWS_WHEEL_TURN = SOUNDS.register(WHEEL_TURN_ID, () ->
            SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, WHEEL_TURN_ID)));

    private static final String BATTLE_MUSIC_ID = "outlands_chimera.battle_music";
    public static final RegistryObject<SoundEvent> BATTLE_MUSIC = SOUNDS.register(BATTLE_MUSIC_ID, () ->
            SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, BATTLE_MUSIC_ID)));

    private static RegistryObject<SoundEvent> chimera(String cue, int range) {
        String path = "outlands_chimera." + cue;
        return SOUNDS.register(path, () -> SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, path), range));
    }

    private ModSounds() { }
}
