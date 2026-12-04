package com.bino.binoschristmas.winter;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registros do inverno (particulas e sons). Chamado pelo construtor do mod: Winter.register(bus)
public final class Winter {
    private Winter() {}

    public static ResourceLocation id(String p) { return ResourceLocation.fromNamespaceAndPath(WinterGate.MODID, p); }

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, WinterGate.MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, WinterGate.MODID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SNOWFLAKE = PARTICLES.register("snowflake", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BREATH = PARTICLES.register("breath", () -> new SimpleParticleType(false));

    public static final DeferredHolder<SoundEvent, SoundEvent> WIND = sound("winter.wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> TEETH = sound("winter.teeth");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String n) {
        return SOUNDS.register(n, () -> SoundEvent.createVariableRangeEvent(id(n)));
    }

    public static void register(IEventBus bus) {
        PARTICLES.register(bus);
        SOUNDS.register(bus);
    }
}
