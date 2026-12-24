package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.NaturalConfig.FoliageOptions;
import com.bino.binosnatural.client.foliage.Flora.Kind;
import com.bino.binosnatural.client.foliage.Flora.Tint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Um pedaco do mundo de 8 x 16 x 8 blocos (24/12): decide o que nasce em cada bloco dele. Tudo sai da posicao do bloco:
// a mesma grama aparece sempre no mesmo lugar, para todos os jogadores.
//  lod 0 = perto (tudo), 1 = medio, 2 = longe (menos tufos, mais largos, sem coberturas nem enfeites)
final class FoliageTile {
    static final int W = 8, H = 16;
    private static final int[] SPOTS = {4, 0, 8, 2, 6, 1, 7, 3, 5};   // ordem dos 9 lugares de cada bloco (espalha bem com poucos)
    private static final RandomSource RANDOM = RandomSource.create();

    final int x0, y0, z0;
    final AABB box;
    final FoliageMesh grass = new FoliageMesh(), plants = new FoliageMesh();
    boolean dirty = true, bent;      // refazer tudo / so reenviar (grama amassada mudou)
    boolean near, taken;             // perto o bastante para balancar as plantas do jogo / tiradas do terreno
    int linger;                      // ticks desenhando as plantas enquanto o terreno as poe de volta
    int lod = 2, seen;
    double dist;

    private ClientLevel level;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    private long seed;

    FoliageTile(int x0, int y0, int z0) {
        this.x0 = x0; this.y0 = y0; this.z0 = z0;
        box = new AABB(x0 - 1, y0, z0 - 1, x0 + W + 1, y0 + H + 2, z0 + W + 1);
    }

    void measure(Vec3 cam) { dist = Math.sqrt(cam.distanceToSqr(x0 + W / 2.0, y0 + H / 2.0, z0 + W / 2.0)); }

    // ------------------------------------------------------------------ montar

    void build(ClientLevel level, LevelChunkSection section, FoliageOptions opts) {
        this.level = level;
        grass.reset();
        boolean wantPlants = near && opts.plants();
        if (linger == 0) plants.reset();
        for (int y = 0; y < H; y++)
            for (int z = z0; z < z0 + W; z++)
                for (int x = x0; x < x0 + W; x++) {
                    BlockState s = section.getBlockState(x & 15, y, z & 15);
                    if (s.isAir()) continue;
                    if (Flora.ground(s)) ground(s, new BlockPos(x, y0 + y, z), opts);
                    else if (wantPlants && SwayModel.sways(s.getBlock())) plant(s, new BlockPos(x, y0 + y, z));
                }
        this.level = null;
    }

    private void ground(BlockState ground, BlockPos pos, FoliageOptions opts) {
        BlockPos up = pos.above();
        BlockState above = level.getBlockState(up);
        boolean snow = above.is(Blocks.SNOW);
        if (snow ? above.getValue(SnowLayerBlock.LAYERS) > 2 : ground.hasProperty(SnowyDirtBlock.SNOWY) && ground.getValue(SnowyDirtBlock.SNOWY)) return;
        if (!snow && !above.isAir() && !(above.canBeReplaced() && above.getFluidState().isEmpty() && !above.is(Blocks.FIRE) && !above.is(Blocks.SOUL_FIRE))
                && !SwayModel.sways(above.getBlock())) return;
        Flora flora = snow ? Flora.SNOWY : Flora.of(ground, level.getBiome(pos), pos);
        if (flora == null) return;
        int sky = level.getBrightness(LightLayer.SKY, up);
        if ((flora == Flora.DESERT || flora == Flora.DUNE) && sky < 10) return;   // areia dentro de casa ou caverna: nada
        seed = mix(pos.asLong());

        // vizinhos: parede encosta (nao atravessar), trilha gasta a grama, agua chama juncos
        float minX = -0.1f, maxX = 1.1f, minZ = -0.1f, maxZ = 1.1f, worn = 1;
        boolean water = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            at.setWithOffset(up, d);
            if (level.getBlockState(at).isSolidRender(level, at)) {
                if (d == Direction.WEST) minX = 0.28f; else if (d == Direction.EAST) maxX = 0.72f;
                else if (d == Direction.NORTH) minZ = 0.28f; else maxZ = 0.72f;
            }
            at.setWithOffset(pos, d);
            BlockState side = level.getBlockState(at);
            if (side.is(Blocks.DIRT_PATH)) worn = 0.62f;
            water |= side.getFluidState().is(FluidTags.WATER);
        }

        // manchas grandes: onde a grama e' mais alta e cheia, onde e' mais seca, onde nascem flores
        float lush = noise(pos.getX() / 9.0, pos.getZ() / 9.0, 1), arid = noise(pos.getX() / 23.0, pos.getZ() / 23.0, 2),
                patch = noise(pos.getX() / 6.0, pos.getZ() / 6.0, 3);
        float shade = 0.5f + 0.5f * sky / 15f;   // embaixo de copa fechada: mais baixa e rala
        int biome = level.getBlockTint(pos, BiomeColors.GRASS_COLOR_RESOLVER);
        if (flora == Flora.MOSSY) biome = 0x9ABD4E;   // o musgo tem cor propria, igual em todo bioma
        int[] light = new int[4];
        float[] ao = new float[4];
        corners(up, light, ao);

        float height = flora.height * worn * opts.height() * (0.72f + 0.56f * lush) * (0.6f + 0.4f * shade);
        float want = 5.5f * opts.density() * flora.density * (0.7f + 0.6f * lush) * shade;
        int count = lod == 0 ? Math.round(want) : lod == 1 ? Math.round(want * 0.6f) : Math.round(want * 0.36f);
        if (want > 0.5f) count = Math.max(1, count);
        float wide = lod == 0 ? 1 : lod == 1 ? 1.18f : 1.4f;
        for (int i = 0; i < count && flora.main.length > 0; i++) {
            Kind kind = flora.main[next(flora.main.length)];
            int spot = SPOTS[i % 9];
            tuft(kind, pos, Mth.clamp((spot % 3 + next()) / 3f, minX, maxX), Mth.clamp((spot / 3 + next()) / 3f, minZ, maxZ),
                    height * (0.8f + 0.4f * next()), wide, biome, arid, light, ao);
        }
        if (lod == 2 || snow) return;
        seed = mix(pos.asLong() ^ 0x5DEECE66DL);   // enfeites: iguais nos dois niveis de perto
        if (water && opts.biomePlants() && next() < 0.38f && (flora == Flora.SWAMP || flora == Flora.PLAINS || flora == Flora.JUNGLE
                || flora == Flora.MEADOW || flora == Flora.FOREST || flora == Flora.SAVANNA || flora == Flora.MUD))
            for (int i = 0; i < 2; i++) tuft(Kind.REED, pos, Mth.clamp(next(), minX, maxX), Mth.clamp(next(), minZ, maxZ), 0.8f + 0.35f * next(), 1, biome, arid, light, ao);
        if (opts.biomePlants() && flora.extras.length > 0 && next() < flora.extraChance * (patch > 0.55f ? 2.2f : 0.5f)) {
            // mesma mancha = mesma planta quase sempre (flores nascem em grupos)
            int pick = next() < 0.75f ? (int) (noise(pos.getX() / 17.0, pos.getZ() / 17.0, 4) * flora.extras.length) : next(flora.extras.length);
            tuft(flora.extras[Math.min(pick, flora.extras.length - 1)], pos, Mth.clamp(0.2f + 0.6f * next(), minX, maxX), Mth.clamp(0.2f + 0.6f * next(), minZ, maxZ),
                    opts.height() * (0.85f + 0.35f * next()), 1, biome, arid, light, ao);
        }
        if (flora.cover != null && opts.biomePlants() && next() < flora.coverChance * (patch > 0.5f ? 1.5f : 0.6f)) cover(flora.cover, pos, biome, light, ao);
    }

    // um tufo: dois cartoes cruzados, abertos para fora
    private void tuft(Kind kind, BlockPos pos, float cx, float cz, float scale, float wide, int biome, float arid, int[] light, float[] ao) {
        TextureAtlasSprite sp = sprite(kind);
        float w = kind.width * wide * (0.88f + 0.24f * next()) / 2, h = kind.height * scale;
        float yaw = next() * Mth.PI, lean = h * (0.10f + 0.22f * next());
        float tipShade = 0.90f + 0.20f * next(), dry = Mth.clamp((arid - 0.45f) * 0.9f + (next() - 0.5f) * 0.25f, 0, 0.45f);
        int tip = tint(kind, biome, dry, tipShade);
        int foot = tint(kind, biome, dry * 0.3f, Mth.lerp(cz, Mth.lerp(cx, ao[0], ao[1]), Mth.lerp(cx, ao[2], ao[3])));
        int lit = blend(light, cx, cz);
        float x = pos.getX() - x0 + cx, z = pos.getZ() - z0 + cz, y = pos.getY() - y0 + 1;
        BlockState as = Blocks.SHORT_GRASS.defaultBlockState();
        for (int c = 0; c < 2; c++) {
            float a = yaw + c * Mth.HALF_PI, dx = Mth.cos(a) * w, dz = Mth.sin(a) * w;
            float side = c == 0 ? 1 : -1, lx = -Mth.sin(a) * lean * side, lz = Mth.cos(a) * lean * side;
            int f = grass.face(as, x, z, y, 1);
            grass.vert(f, 0, x - dx + lx, y + h, z - dz + lz, sp.getU0(), sp.getV0(), tip, lit);
            grass.vert(f, 1, x - dx, y, z - dz, sp.getU0(), sp.getV1(), foot, lit);
            grass.vert(f, 2, x + dx, y, z + dz, sp.getU1(), sp.getV1(), foot, lit);
            grass.vert(f, 3, x + dx + lx, y + h, z + dz + lz, sp.getU1(), sp.getV0(), tip, lit);
        }
    }

    // cobertura deitada no chao, girada de 4 jeitos
    private void cover(Kind kind, BlockPos pos, int biome, int[] light, float[] ao) {
        TextureAtlasSprite sp = sprite(kind);
        float x = pos.getX() - x0, z = pos.getZ() - z0, y = pos.getY() - y0 + 1 + 0.004f + 0.008f * next();
        int turn = next(4);
        int f = grass.face(Blocks.MOSS_CARPET.defaultBlockState(), x + 0.5f, z + 0.5f, y, 0);
        int[] cx = {0, 0, 1, 1}, cz = {0, 1, 1, 0};
        for (int n = 0; n < 4; n++) {
            int t = (n + turn) & 3, k = cx[n] + cz[n] * 2;
            grass.vert(f, n, x + cx[n], y, z + cz[n], cx[t] == 0 ? sp.getU0() : sp.getU1(), cz[t] == 0 ? sp.getV0() : sp.getV1(),
                    tint(kind, biome, 0, ao[k]), light[k]);
        }
    }

    // planta do jogo, com as faces do modelo dela
    private void plant(BlockState state, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (linger > 0 || !(mc.getBlockRenderer().getBlockModel(state) instanceof SwayModel model)) return;
        BlockColors colors = mc.getBlockColors();
        Vec3 off = state.getOffset(level, pos);
        float x = pos.getX() - x0 + (float) off.x, y = pos.getY() - y0 + (float) off.y, z = pos.getZ() - z0 + (float) off.z;
        boolean top = state.hasProperty(DoublePlantBlock.HALF) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
        float floor = pos.getY() - y0 - (top ? 1 : 0);
        int light = LevelRenderer.getLightColor(level, state, pos);
        for (BakedQuad q : model.plant(level, pos, state, RANDOM)) {
            int rgb = q.isTinted() ? colors.getColor(state, level, pos, q.getTintIndex()) : -1;
            float shade = level.getShade(q.getDirection(), q.isShade());
            int[] v = q.getVertices();
            int stride = v.length / 4;
            int f = plants.face(state, pos.getX() - x0 + 0.5f, pos.getZ() - z0 + 0.5f, floor, 0.8f);
            for (int n = 0; n < 4; n++) {
                int o = n * stride, own = v[o + 3];   // cor do vertice no modelo: ABGR
                int argb = 0xFF000000 | mul(rgb >> 16, own, shade) << 16 | mul(rgb >> 8, own >> 8, shade) << 8 | mul(rgb, own >> 16, shade);
                plants.vert(f, n, x + Float.intBitsToFloat(v[o]), y + Float.intBitsToFloat(v[o + 1]), z + Float.intBitsToFloat(v[o + 2]),
                        Float.intBitsToFloat(v[o + 4]), Float.intBitsToFloat(v[o + 5]), argb, light);
            }
        }
    }

    private static int mul(int a, int b, float k) { return Math.min(255, (int) ((a & 255) * (b & 255) / 255f * k)); }

    private TextureAtlasSprite sprite(Kind kind) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(kind.textures[next(kind.textures.length)]);
    }

    // ------------------------------------------------------------------ cor e luz

    private static int tint(Kind kind, int biome, float dry, float shade) {
        int c = kind.tint == Tint.OWN ? 0xFFFFFF : biome;
        if (kind.tint != Tint.OWN) {
            float straw = kind.tint == Tint.STRAW ? 0.55f + 0.3f * dry : dry * 0.6f;
            c = channel(c, 16, 0xFF, straw) << 16 | channel(c, 8, 0xE2, straw) << 8 | channel(c, 0, 0x8C, straw);
        }
        return 0xFF000000 | scale(c >> 16, shade) << 16 | scale(c >> 8, shade) << 8 | scale(c, shade);
    }

    private static int channel(int c, int shift, int to, float k) { return (int) Mth.lerp(k, c >> shift & 255, to); }
    private static int scale(int c, float k) { return Mth.clamp((int) ((c & 255) * k), 0, 255); }

    // luz e sombra de canto nos 4 cantos do bloco (NW, NE, SW, SE): a mesma conta do chao do jogo, para a grama
    // nascer com a cor exata do chao embaixo dela
    private void corners(BlockPos up, int[] light, float[] ao) {
        int[][] l = new int[3][3];
        float[][] s = new float[3][3];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++) {
                at.set(up.getX() + i - 1, up.getY(), up.getZ() + j - 1);
                BlockState b = level.getBlockState(at);
                boolean solid = b.isSolidRender(level, at);
                l[i][j] = solid ? -1 : LevelRenderer.getLightColor(level, b, at);
                s[i][j] = b.getShadeBrightness(level, at);
            }
        for (int c = 0; c < 4; c++) {
            int i = c & 1, j = c >> 1, block = 0, sky = 0, n = 0;
            float a = 0;
            for (int p = i; p <= i + 1; p++)
                for (int q = j; q <= j + 1; q++) {
                    a += s[p][q];
                    if (l[p][q] < 0) continue;
                    block += l[p][q] & 0xFFFF;
                    sky += l[p][q] >> 16 & 0xFFFF;
                    n++;
                }
            light[c] = n == 0 ? 0 : sky / n << 16 | block / n;
            ao[c] = a / 4;
        }
    }

    private static int blend(int[] l, float x, float z) {
        x = Mth.clamp(x, 0, 1); z = Mth.clamp(z, 0, 1);
        int sky = (int) Mth.lerp(z, Mth.lerp(x, l[0] >> 16, l[1] >> 16), Mth.lerp(x, l[2] >> 16, l[3] >> 16));
        int block = (int) Mth.lerp(z, Mth.lerp(x, l[0] & 0xFFFF, l[1] & 0xFFFF), Mth.lerp(x, l[2] & 0xFFFF, l[3] & 0xFFFF));
        return sky << 16 | block;
    }

    // ------------------------------------------------------------------ sorteio pela posicao

    private static long mix(long v) {
        v = (v ^ v >>> 30) * 0xBF58476D1CE4E5B9L;
        v = (v ^ v >>> 27) * 0x94D049BB133111EBL;
        return v ^ v >>> 31;
    }

    private float next() {
        seed += 0x9E3779B97F4A7C15L;
        return (mix(seed) >>> 40) / (float) (1 << 24);
    }

    private int next(int n) { return (int) (next() * n); }

    // ruido suave de 0 a 1 (manchas)
    private static float noise(double x, double z, int salt) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        float fx = (float) (x - ix), fz = (float) (z - iz);
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        return Mth.lerp(fz, Mth.lerp(fx, dot(ix, iz, salt), dot(ix + 1, iz, salt)), Mth.lerp(fx, dot(ix, iz + 1, salt), dot(ix + 1, iz + 1, salt)));
    }

    private static float dot(int x, int z, int salt) { return (mix(x * 341873128712L + z * 132897987541L + salt * 7919L) >>> 40) / (float) (1 << 24); }

    void close() { grass.close(); plants.close(); }
}
