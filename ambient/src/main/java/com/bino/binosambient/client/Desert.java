package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

// Deserto e terras aridas: areia correndo rente ao chao nas rajadas, redemoinho nas horas quentes e arbustos rolando.
final class Desert {
    private Desert() {}

    private static Vec3 devil;
    private static int left;

    static boolean is(Holder<Biome> b) { return b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BADLANDS); }

    static void clear() { left = 0; }

    /** 0 = aqui nao ha areia solta */
    private static int sand(ClientLevel level, double x, double z) {
        BlockState s = level.getBlockState(BlockPos.containing(x, Ground.top(level, x, z) - 1, z));
        return s.is(Blocks.RED_SAND) || s.is(BlockTags.TERRACOTTA) ? 0xC9763F : s.is(BlockTags.SAND) ? 0xE8D6A4 : 0;
    }

    static void tick(ClientLevel level, Vec3 at, int weeds, float amount) {
        RandomSource r = level.random;
        if (left > 0) whirl(level, r);
        if (level.getRainLevel(1f) > 0.2f || !is(level.getBiome(BlockPos.containing(at)))) return;
        float gust = Mth.clamp((Wind.strength - 0.12f) * 14, 0.08f, 1);   // com tempo seco a rajada vai de 0,12 a 0,20
        for (int i = 0; i < 3; i++) {
            if (r.nextFloat() > gust * amount) continue;
            double x = at.x + (r.nextDouble() - 0.5) * 34 - Wind.dir.x * 8, z = at.z + (r.nextDouble() - 0.5) * 34 - Wind.dir.z * 8;
            int c = sand(level, x, z);
            if (c != 0) Motes.dust(level, x, Ground.top(level, x, z) + 0.06 + r.nextDouble() * r.nextDouble() * 0.7, z,
                    Wind.dir.scale(0.12 + gust * 0.16 + r.nextDouble() * 0.05), c, 0.16f, 26);
        }
        long time = level.getDayTime() % 24000;
        if (left <= 0 && time > 2500 && time < 10500 && r.nextInt(6000) == 0) {
            double a = r.nextDouble() * 6.28, d = 14 + r.nextDouble() * 16;
            devil = at.add(Math.cos(a) * d, 0, Math.sin(a) * d);
            left = sand(level, devil.x, devil.z) != 0 ? 240 + r.nextInt(200) : 0;
        }
        if (weeds < 2 && r.nextInt(900) == 0) {
            Vec3 side = Wind.dir.yRot(Mth.HALF_PI);
            double off = (r.nextDouble() - 0.5) * 40, back = 26 + r.nextDouble() * 16, x = at.x - Wind.dir.x * back + side.x * off, z = at.z - Wind.dir.z * back + side.z * off;
            if (Ground.loaded(level, x, z) && sand(level, x, z) != 0 && Math.abs(Ground.top(level, x, z) - at.y) < 20) Ambience.add(new Tumbleweed(level, x, z));
        }
    }

    /** coluna que gira, mais larga em cima, e anda devagar com o vento */
    private static void whirl(ClientLevel level, RandomSource r) {
        left--;
        devil = devil.add(Wind.dir.x * 0.06 + Mth.sin(left * 0.05f) * 0.05, 0, Wind.dir.z * 0.06 + Mth.cos(left * 0.037f) * 0.05);
        int c = Ground.loaded(level, devil.x, devil.z) ? sand(level, devil.x, devil.z) : 0;
        if (c == 0) { left = Math.min(left, 0); return; }
        double base = Ground.top(level, devil.x, devil.z);
        for (int i = 0; i < 7; i++) {
            double h = r.nextDouble() * 5.5, a = r.nextDouble() * 6.28, wide = 0.25 + h * 0.20;
            Motes.dust(level, devil.x + Math.cos(a) * wide, base + h, devil.z + Math.sin(a) * wide, new Vec3(-Math.sin(a) * 0.16, 0.09, Math.cos(a) * 0.16), c, 0.2f, 12);
        }
    }
}
