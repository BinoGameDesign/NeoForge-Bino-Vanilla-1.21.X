package com.bino.binosambient.client;

import com.bino.binosambient.AmbientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

// O que se ouve sem ver: grilos a noite, sapos no pantano, pica-pau na mata e chamados raros ao longe.
// Os sons nao sao registrados no jogo (o mod e' so do cliente): basta o nome no sounds.json.
final class Soundscape {
    private Soundscape() {}

    static final SoundSource SOURCE = SoundSource.AMBIENT;
    private static final SoundEvent CRICKETS = sound("crickets"), WOLF = sound("wolf"), COYOTE = sound("coyote"), LOON = sound("loon"), WOODPECKER = sound("woodpecker");
    private static Crickets crickets;
    private static int far = 1200;

    static SoundEvent sound(String name) { return SoundEvent.createVariableRangeEvent(Models.id(name)); }

    static void play(ClientLevel level, SoundEvent e, double x, double y, double z, float volume, float pitch) {
        float k = volume * AmbientConfig.volume() * (0.55f + level.random.nextFloat() * 0.45f);   // um mais perto, outro mais longe
        if (k > 0.01f) level.playLocalSound(x, y, z, e, SOURCE, k, pitch, true);
    }

    static void tick(Minecraft mc, ClientLevel level, Vec3 at, boolean calm) {
        RandomSource r = level.random;
        BlockPos p = BlockPos.containing(at);
        Holder<Biome> b = level.getBiome(p);
        boolean night = Ambience.night(level), cold = b.value().coldEnoughToSnow(p), open = level.getBrightness(LightLayer.SKY, p) > 6;
        boolean dry = b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BADLANDS), sea = b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_BEACH);
        boolean woods = b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA), swamp = b.is(Tags.Biomes.IS_SWAMP);
        Crickets.want = calm && night && open && !cold && !sea ? dry ? 0.12f : 0.3f : 0;
        if (level.getGameTime() % 20 == 0 && Crickets.want > 0 && AmbientConfig.volume() > 0 && (crickets == null || !mc.getSoundManager().isActive(crickets))) mc.getSoundManager().play(crickets = new Crickets());
        if (!calm || !open) return;
        if (swamp && night && r.nextInt(160) == 0) around(level, SoundEvents.FROG_AMBIENT, at, 6 + r.nextDouble() * 12, 0.5f, 0.8f + r.nextFloat() * 0.4f);
        if (woods && !night && r.nextInt(3000) == 0) around(level, WOODPECKER, at.add(0, 6, 0), 16 + r.nextDouble() * 8, 1, 0.95f + r.nextFloat() * 0.1f);
        if (--far > 0) return;
        far = 2400 + r.nextInt(3600);   // a cada 2 a 5 minutos
        SoundEvent call = !night ? null : dry ? COYOTE : b.is(BiomeTags.IS_TAIGA) || cold && !sea ? r.nextBoolean() ? WOLF : LOON : b.is(BiomeTags.IS_RIVER) || swamp ? LOON : null;
        if (call != null) around(level, call, at.add(0, 4, 0), 30 + r.nextDouble() * 8, 1, 0.95f + r.nextFloat() * 0.1f);
    }

    private static void around(ClientLevel level, SoundEvent e, Vec3 at, double dist, float volume, float pitch) {
        double a = level.random.nextDouble() * Math.PI * 2;
        play(level, e, at.x + Math.cos(a) * dist, at.y, at.z + Math.sin(a) * dist, volume, pitch);
    }

    /** laco que acompanha o jogador e entra e sai devagar */
    private static final class Crickets extends AbstractTickableSoundInstance {
        static float want;
        private int age;

        Crickets() {
            super(CRICKETS, SOURCE, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.001f;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            float to = Minecraft.getInstance().level == null ? 0 : want * AmbientConfig.volume() * (0.55f + 0.45f * Mth.sin(++age * 0.007f) * Mth.sin(age * 0.0023f + 1));   // o coro cresce e quase se cala
            volume = Math.max(0.001f, Mth.lerp(0.015f, volume, to));
            if (to == 0 && volume < 0.004f) stop();
        }

        @Override public boolean canStartSilent() { return true; }
    }
}
