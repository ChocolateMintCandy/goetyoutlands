package com.mint.goetyoutlands.Register;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, goety_outlands.MOD_ID);
    public static final RegistryObject<SimpleParticleType> SOUL_BOLT_TRAIL =
            PARTICLES.register("ominous_soul_bolt_trail", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> SOUL_BOLT_IMPACT =
            PARTICLES.register("ominous_soul_bolt_impact", () -> new SimpleParticleType(false));

    public static final RegistryObject<SimpleParticleType> MECH_ARM_WAVE = mech("arm_wave");
    public static final RegistryObject<SimpleParticleType> MECH_QUAD_WAVE = mech("quad_wave");
    public static final RegistryObject<SimpleParticleType> MECH_CHIP = mech("chip");
    public static final RegistryObject<SimpleParticleType> MECH_ENERGY_IMPACT = mech("energy_impact");
    public static final RegistryObject<SimpleParticleType> MECH_MISSILE_RING = mech("missile_impact_ring");
    public static final RegistryObject<SimpleParticleType> MECH_MISSILE_SHARDS = mech("missile_impact_shards");
    public static final RegistryObject<SimpleParticleType> MECH_MISSILE_FLASH = mech("missile_impact_flash");
    private static RegistryObject<SimpleParticleType> mech(String name) {
        return PARTICLES.register("outlands_chimera_" + name, () -> new SimpleParticleType(false));
    }

    private ModParticles() { }
}
