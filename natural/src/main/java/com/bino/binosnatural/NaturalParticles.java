package com.bino.binosnatural;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

// Particulas do Natural+ (02/12): respingo branco do mar (cristas quebrando, proa do barco).
public final class NaturalParticles {
    private NaturalParticles() {}

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, BinosNatural.MOD_ID);
    public static final Supplier<SimpleParticleType> SEA_SPRAY = PARTICLES.register("sea_spray", () -> new SimpleParticleType(false));
}
