package com.bino.binosocean;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

// Particulas do Ocean+: respingo branco do mar.
public final class OceanParticles {
    private OceanParticles() {}

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, BinosOcean.MOD_ID);
    public static final Supplier<SimpleParticleType> SEA_SPRAY = PARTICLES.register("sea_spray", () -> new SimpleParticleType(false));
}
