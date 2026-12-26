package com.bino.binosnatural;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

// Particulas do Natural+: as da agua (26/12, client/water/WaterFx) e as da folhagem (24/12, client/foliage/FoliageLife).
public final class NaturalParticles {
    private NaturalParticles() {}

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, BinosNatural.MOD_ID);
    public static final Supplier<SimpleParticleType> WATER_SPRAY = PARTICLES.register("water_spray", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> WATER_FOAM = PARTICLES.register("water_foam", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> WATER_BUBBLE = PARTICLES.register("water_bubble", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> WATER_LEAF = PARTICLES.register("water_leaf", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> WATER_TWIG = PARTICLES.register("water_twig", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> GRASS_BIT = PARTICLES.register("grass_bit", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> POLLEN = PARTICLES.register("pollen", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> FLUFF = PARTICLES.register("fluff", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> FIREFLY = PARTICLES.register("firefly", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> BUTTERFLY = PARTICLES.register("butterfly", () -> new SimpleParticleType(false));
}
