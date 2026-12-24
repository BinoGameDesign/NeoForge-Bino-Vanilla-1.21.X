package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.NaturalConfig.FoliageOptions;
import com.bino.binosnatural.client.foliage.Flora.Kind;
import com.bino.binosnatural.client.foliage.Flora.Shape;
import com.bino.binosnatural.client.foliage.Flora.Tint;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrassBlock;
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
//  lod 0 = perto (tudo), 1 = medio, 2 = longe (menos folhas, mais largas, sem coberturas)
final class FoliageTile {
    static final int W = 8, H = 16;
    private static final int[] SPOTS = {4, 0, 8, 2, 6, 1, 7, 3, 5};   // ordem dos 9 lugares de cada bloco (espalha bem com poucos)
    private static final Set<Flora> REEDS = EnumSet.of(Flora.SWAMP, Flora.PLAINS, Flora.JUNGLE, Flora.MEADOW, Flora.FOREST, Flora.SAVANNA, Flora.MUD);
    private static final ResourceLocation STEM = Flora.texture("stem"), STALK = Flora.texture("stalk");
    private static final BlockState TUFT = Blocks.SHORT_GRASS.defaultBlockState();   // o que o shaderpack acha que e'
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
    // o bloco que esta sendo montado agora: canto dele no pedaco, cor do bioma, tom da mancha, luz e sombra dos 4 cantos
    private float rootX, rootY, rootZ, hue, dryness;
    private int biome;
    private final int[] light = new int[4];
    private final float[] ao = new float[4];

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
        boolean water = false, green = false;
        int border = 0;   // lados com calcada ou trilha: a grama avanca um pouco por cima
        for (Direction d : Direction.Plane.HORIZONTAL) {
            at.setWithOffset(up, d);
            boolean wall = level.getBlockState(at).isSolidRender(level, at), open = level.getBlockState(at).isAir();
            if (wall) {
                if (d == Direction.WEST) minX = 0.26f; else if (d == Direction.EAST) maxX = 0.74f;
                else if (d == Direction.NORTH) minZ = 0.26f; else maxZ = 0.74f;
            }
            at.setWithOffset(pos, d);
            BlockState side = level.getBlockState(at);
            if (side.is(Blocks.DIRT_PATH)) worn = 0.75f;
            if (open && (side.is(Blocks.DIRT_PATH) || side.isSolidRender(level, at) && !Flora.ground(side))) border |= 1 << d.get2DDataValue();
            water |= side.getFluidState().is(FluidTags.WATER);
            green |= side.getBlock() instanceof GrassBlock || side.is(Blocks.PODZOL);
        }
        if (flora == Flora.DIRT && (!green || sky < 9)) return;

        // manchas: onde a grama e' mais alta, onde e' mais seca, onde nascem flores, onde a folhagem rasteira toma conta
        int px = pos.getX(), pz = pos.getZ();
        float lush = noise(px / 9.0, pz / 9.0, 1), arid = noise(px / 23.0, pz / 23.0, 2), patch = noise(px / 6.0, pz / 6.0, 3);
        float field = noise(px / 7.0, pz / 7.0, 5) * 0.7f + noise(px / 2.6, pz / 2.6, 6) * 0.3f;
        float mat = opts.biomePlants() && !snow && flora.mats.length > 0 ? Mth.clamp((field - (0.82f - 0.64f * flora.matArea)) / 0.16f, 0, 1) : 0;
        hue = noise(px / 13.0, pz / 13.0, 7) * 2 - 1;
        dryness = arid;
        float shade = 0.5f + 0.5f * sky / 15f;   // embaixo de copa fechada: mais baixa e rala
        biome = level.getBlockTint(pos, BiomeColors.GRASS_COLOR_RESOLVER);
        if (flora == Flora.MOSSY) biome = 0x9ABD4E;   // o musgo tem cor propria, igual em todo bioma
        corners(up, light, ao);
        rootX = px - x0; rootZ = pz - z0; rootY = pos.getY() - y0 + 1;

        // grama
        if (flora.main.length > 0) {
            float height = flora.height * worn * opts.height() * (0.72f + 0.56f * lush) * (0.6f + 0.4f * shade);
            float want = 8.5f * opts.density() * flora.density * (0.75f + 0.5f * lush) * shade * (1 - 0.7f * mat);
            int count = (int) (want * (lod == 0 ? 1 : lod == 1 ? 0.42f : 0.26f) + next());
            float wide = lod == 0 ? 1 : lod == 1 ? 1.3f : 1.7f;
            for (int i = 0; i < count; i++) {
                Kind kind = flora.main[next(flora.main.length)];
                int spot = SPOTS[i % 9];
                cards(kind, Mth.clamp((spot % 3 + next()) / 3f, minX, maxX), Mth.clamp((spot / 3 + next()) / 3f, minZ, maxZ), height * (0.75f + 0.5f * next()), wide);
            }
            if (lod == 0 && worn * flora.density > 0.3f)
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    reseed(pos, 10 + d.get2DDataValue());
                    if ((border >> d.get2DDataValue() & 1) == 0) continue;
                    rootY -= 0.07f;   // a trilha e' 1 px mais baixa que a grama
                    for (int i = 0; i < 2; i++) {
                        float along = next(), out = 0.52f + 0.22f * next();
                        cards(Kind.SHORT, 0.5f + d.getStepX() * out + d.getStepZ() * (along - 0.5f), 0.5f + d.getStepZ() * out + d.getStepX() * (along - 0.5f), height * 0.8f, 0.8f);
                    }
                    rootY += 0.07f;
                }
        }
        // folhagem rasteira: cheia no meio da mancha, rala na beira
        if (mat > 0) {
            reseed(pos, 20);
            Kind kind = pick(flora.mats, pos, 19, 8);
            if (lod == 2 && kind == Kind.ROUND) kind = Kind.LEAFY;   // de longe e' igual e custa menos
            boolean round = kind.shape == Shape.ROUND;
            float want = (round ? 14 : 10) * mat * Math.min(1.4f, opts.density());
            int count = (int) (want * (lod == 0 ? 1 : lod == 1 ? 0.38f : 0.15f) + next());
            float wide = lod == 0 ? 1 : lod == 1 ? 1.5f : 2.2f;
            for (int i = 0; i < count; i++) {
                float x = Mth.clamp(next(), minX, maxX), z = Mth.clamp(next(), minZ, maxZ);
                if (round) roundLeaf(kind, x, z, wide); else leaves(kind, x, z, wide, i / Math.max(1f, want));
            }
        }
        if (snow) return;
        if (water && opts.biomePlants() && REEDS.contains(flora)) {
            reseed(pos, 30);
            if (next() < 0.38f)
                for (int i = 0; i < 2; i++) cards(Kind.REED, Mth.clamp(next(), minX, maxX), Mth.clamp(next(), minZ, maxZ), 0.8f + 0.35f * next(), 1);
        }
        reseed(pos, 40);
        if (opts.biomePlants() && flora.extras.length > 0 && next() < flora.extraChance * (patch > 0.55f ? 2.2f : 0.5f)) {
            Kind kind = pick(flora.extras, pos, 17, 4);
            float x = Mth.clamp(0.2f + 0.6f * next(), minX, maxX), z = Mth.clamp(0.2f + 0.6f * next(), minZ, maxZ), size = opts.height() * (0.8f + 0.4f * next());
            switch (kind.shape) {
                case FRONDS -> fronds(kind, x, z, size);
                case MUSHROOM -> { for (int i = 1 + next(3); i > 0; i--) mushroom(kind, x + (next() - 0.5f) * 0.45f, z + (next() - 0.5f) * 0.45f, 0.6f + 0.6f * next()); }
                default -> cards(kind, x, z, size, 1);
            }
        }
        reseed(pos, 50);
        if (lod < 2 && flora.cover != null && opts.biomePlants() && next() < flora.coverChance * (patch > 0.5f ? 1.5f : 0.6f)) cover(flora.cover);
    }

    // mesma regiao = mesma planta quase sempre (nascem em grupos)
    private Kind pick(Kind[] kinds, BlockPos pos, double size, int salt) {
        int i = next() < 0.75f ? (int) (noise(pos.getX() / size, pos.getZ() / size, salt) * kinds.length) : next(kinds.length);
        return kinds[Math.min(i, kinds.length - 1)];
    }

    // ------------------------------------------------------------------ formas (cx, cz = lugar dentro do bloco)

    // dois cartoes cruzados, abertos para fora: grama, flores, juncos
    private void cards(Kind kind, float cx, float cz, float scale, float wide) {
        TextureAtlasSprite sp = sprite(kind);
        float w = kind.width * wide * (0.88f + 0.24f * next()) / 2, h = kind.height * scale;
        float yaw = next() * Mth.PI, lean = h * (0.08f + 0.26f * next());
        float dry = Mth.clamp((dryness - 0.45f) * 0.9f + (next() - 0.5f) * 0.25f, 0, 0.45f);
        int tip = tint(kind, dry, 0.90f + 0.20f * next()), foot = tint(kind, dry * 0.3f, 0.92f * shadow(cx, cz)), lit = blend(cx, cz);
        float x = rootX + cx, z = rootZ + cz, y = rootY, cut = empty(sp);
        h *= 1 - cut;
        lean *= 1 - cut;
        for (int c = 0; c < (lod == 2 ? 1 : 2); c++) {   // longe: um cartao so, mais largo
            float a = yaw + c * Mth.HALF_PI, dx = Mth.cos(a) * w, dz = Mth.sin(a) * w;
            float side = c == 0 ? 1 : -1, lx = -Mth.sin(a) * lean * side, lz = Mth.cos(a) * lean * side;
            quad(sp, cut, 1, x, z, x - dx + lx, y + h, z - dz + lz, x - dx, y, z - dz, x + dx, y, z + dz, x + dx + lx, y + h, z + dz + lz, tip, foot, lit);
        }
    }

    // ramo de folhas quase deitado, inclinado para um lado qualquer; os ultimos ficam por cima dos primeiros
    private void leaves(Kind kind, float cx, float cz, float wide, float layer) {
        TextureAtlasSprite sp = sprite(kind);
        float r = kind.width * wide * (0.75f + 0.5f * next()) / 2, yaw = next() * Mth.TWO_PI, tilt = 0.15f + 0.50f * next();
        float y = rootY + 0.03f + kind.height * (0.25f + 0.75f * layer) * (0.7f + 0.6f * next());
        int high = tint(kind, 0, 0.94f + 0.18f * next()), low = tint(kind, 0, (0.66f + 0.20f * layer) * shadow(cx, cz));
        slab(sp, rootX + cx, y, rootZ + cz, r, yaw, tilt, high, low, blend(cx, cz));
    }

    // folha redonda na ponta de um cabinho fino
    private void roundLeaf(Kind kind, float cx, float cz, float wide) {
        TextureAtlasSprite sp = sprite(kind);
        float r = kind.width * wide * (0.65f + 0.7f * next()) / 2, h = kind.height * (0.35f + 0.85f * next());
        float yaw = next() * Mth.TWO_PI, tilt = 0.10f + 0.45f * next();
        int high = tint(kind, 0, 0.92f + 0.20f * next()), low = tint(kind, 0, 0.80f * shadow(cx, cz)), lit = blend(cx, cz);
        float x = rootX + cx, z = rootZ + cz, bx = x + (next() - 0.5f) * 0.12f, bz = z + (next() - 0.5f) * 0.12f;
        if (lod == 0) {
            float sx = Mth.cos(yaw) * 0.014f, sz = Mth.sin(yaw) * 0.014f;
            quad(atlas(STEM), 0, 1, x, z, x - sx, rootY + h, z - sz, bx - sx, rootY, bz - sz, bx + sx, rootY, bz + sz, x + sx, rootY + h, z + sz, low, low, lit);
        }
        slab(sp, x, rootY + h, z, r, yaw, tilt, high, low, lit);
    }

    // quadrado de lado 2r com centro em (x, y, z), virado para yaw e levantado de um lado por tilt
    private void slab(TextureAtlasSprite sp, float x, float y, float z, float r, float yaw, float tilt, int high, int low, int lit) {
        float c = Mth.cos(yaw), s = Mth.sin(yaw), up = Mth.sin(tilt) * r, f = Mth.cos(tilt) * r;
        quad(sp, 0, 1, x, z, x + c * f + s * r, y + up, z + s * f - c * r, x - c * f + s * r, y - up, z - s * f - c * r,
                x - c * f - s * r, y - up, z - s * f + c * r, x + c * f - s * r, y + up, z + s * f + c * r, high, low, lit);
    }

    // samambaia e folha larga: folhas saindo do meio que sobem e caem para fora, em pedacos (menos pedacos longe)
    private void fronds(Kind kind, float cx, float cz, float size) {
        boolean fern = kind == Kind.FERN;
        int count = lod == 2 ? 3 : fern && lod == 0 ? 7 : 5, parts = lod == 0 ? 4 : lod == 1 ? 2 : 1, lit = blend(cx, cz);
        float turn = next() * Mth.TWO_PI, dark = shadow(cx, cz), x = rootX + cx, z = rootZ + cz;
        for (int i = 0; i < count; i++) {
            TextureAtlasSprite sp = sprite(kind);
            float a = turn + (i + 0.6f * next()) * Mth.TWO_PI / count, len = kind.height * size * (0.75f + 0.4f * next()), rise = 1.05f + 0.35f * next();
            float dx = Mth.cos(a), dz = Mth.sin(a), w = kind.width * size * (0.85f + 0.3f * next()) / 2, out = 0.02f, y = rootY, tone = 0.90f + 0.22f * next();
            int before = tint(kind, 0, 0.62f * dark);
            for (int p = 0; p < parts; p++) {
                float t = (p + 0.5f) / parts, slope = rise - t * (fern ? 1.75f : 1.5f), step = len / parts;
                float out2 = out + Mth.cos(slope) * step, y2 = Math.max(rootY + 0.02f, y + Mth.sin(slope) * step);
                int after = tint(kind, 0, tone * Mth.lerp((p + 1f) / parts, 0.78f, 1.04f));
                float v0 = 1 - (p + 1f) / parts, v1 = 1 - (float) p / parts;
                quad(sp, v0, v1, x, z, x + dx * out2 + dz * w, y2, z + dz * out2 - dx * w, x + dx * out + dz * w, y, z + dz * out - dx * w,
                        x + dx * out - dz * w, y, z + dz * out + dx * w, x + dx * out2 - dz * w, y2, z + dz * out2 + dx * w, after, before, lit);
                out = out2; y = y2; before = after;
            }
        }
    }

    // cogumelo de duas caixas: pe e chapeu
    private void mushroom(Kind kind, float cx, float cz, float size) {
        TextureAtlasSprite cap = sprite(kind), stalk = atlas(STALK);
        float h = kind.height * size, w = kind.width * size / 2, x = rootX + cx, z = rootZ + cz;
        int lit = blend(cx, cz);
        box(stalk, x, z, w * 0.32f, rootY, rootY + h, lit, false);
        box(cap, x, z, w, rootY + h * 0.72f, rootY + h * 0.72f + w * 0.85f, lit, true);
        if (lod == 0) box(cap, x, z, w * 0.62f, rootY + h * 0.72f + w * 0.85f, rootY + h * 0.72f + w * 1.25f, lit, true);
    }

    private void box(TextureAtlasSprite sp, float x, float z, float r, float y0, float y1, int lit, boolean lids) {
        for (int i = 0; i < 4; i++) {
            Direction d = Direction.from2DDataValue(i);
            float nx = d.getStepX() * r, nz = d.getStepZ() * r;
            int c = gray(d.getAxis() == Direction.Axis.Z ? 0.86f : 0.72f);   // sombra de lado, como nos blocos
            quad(sp, 0, 0.5f, x, z, x + nx - nz, y1, z + nz + nx, x + nx - nz, y0, z + nz + nx, x + nx + nz, y0, z + nz - nx, x + nx + nz, y1, z + nz - nx, c, c, lit);
        }
        if (!lids) return;
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? y0 : y1;
            int c = gray(i == 0 ? 0.55f : 1);
            quad(sp, 0, 1, x, z, x - r, y, z - r, x - r, y, z + r, x + r, y, z + r, x + r, y, z - r, c, c, lit);
        }
    }

    // vertices na ordem: 0 = ponta esquerda, 1 = base esquerda, 2 = base direita, 3 = ponta direita; v0..v1 = parte da textura
    private void quad(TextureAtlasSprite sp, float v0, float v1, float rx, float rz, float ax, float ay, float az, float bx, float by, float bz,
                      float cx, float cy, float cz, float dx, float dy, float dz, int tip, int foot, int lit) {
        int f = grass.face(TUFT, rx, rz, rootY, 1);
        float top = sp.getV(v0), bottom = sp.getV(v1);
        grass.vert(f, 0, ax, ay, az, sp.getU0(), top, tip, lit);
        grass.vert(f, 1, bx, by, bz, sp.getU0(), bottom, foot, lit);
        grass.vert(f, 2, cx, cy, cz, sp.getU1(), bottom, foot, lit);
        grass.vert(f, 3, dx, dy, dz, sp.getU1(), top, tip, lit);
    }

    // cobertura deitada no chao, girada de 4 jeitos
    private void cover(Kind kind) {
        TextureAtlasSprite sp = sprite(kind);
        float x = rootX, z = rootZ, y = rootY + 0.004f + 0.008f * next();
        int turn = next(4), f = grass.face(Blocks.MOSS_CARPET.defaultBlockState(), x + 0.5f, z + 0.5f, y, 0);
        int[] cx = {0, 0, 1, 1}, cz = {0, 1, 1, 0};
        for (int n = 0; n < 4; n++) {
            int t = (n + turn) & 3, k = cx[n] + cz[n] * 2;
            grass.vert(f, n, x + cx[n], y, z + cz[n], cx[t] == 0 ? sp.getU0() : sp.getU1(), cz[t] == 0 ? sp.getV0() : sp.getV1(), tint(kind, 0, ao[k]), light[k]);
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
        int lit = LevelRenderer.getLightColor(level, state, pos);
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
                        Float.intBitsToFloat(v[o + 4]), Float.intBitsToFloat(v[o + 5]), argb, lit);
            }
        }
    }

    private static int mul(int a, int b, float k) { return Math.min(255, (int) ((a & 255) * (b & 255) / 255f * k)); }

    private TextureAtlasSprite sprite(Kind kind) {
        return atlas(kind.textures[next(kind.textures.length)]);
    }

    // parte de cima da textura sem nenhum pixel (0 a 1): o cartao e' cortado ali, para nao gastar a placa de video com nada
    private static final Map<TextureAtlasSprite, Float> EMPTY = new IdentityHashMap<>();
    static void forgetSprites() { EMPTY.clear(); }

    private static float empty(TextureAtlasSprite sp) {
        return EMPTY.computeIfAbsent(sp, k -> {
            int w = k.contents().width(), h = k.contents().height();
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) if (!k.contents().isTransparent(0, x, y)) return (float) y / h;
            return 0f;
        });
    }

    private static TextureAtlasSprite atlas(ResourceLocation id) { return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(id); }

    // ------------------------------------------------------------------ cor e luz

    private int tint(Kind kind, float dry, float shade) {
        if (kind.tint == Tint.OWN) return gray(shade);
        int c = biome;
        float straw = kind.tint == Tint.STRAW ? 0.55f + 0.3f * dry : dry * 0.6f;
        if (kind.tint == Tint.LEAF && hue < 0) c = toward(c, 0xB9C9AE, -hue * 0.55f);           // verde-prata
        else if (kind.tint == Tint.LEAF) c = toward(c, (c >> 1 & 0x7F7F7F) + 0x001A0C, hue * 0.55f);   // verde fundo
        else c = toward(c, 0xFFE28C, straw);
        return 0xFF000000 | scale(c >> 16, shade) << 16 | scale(c >> 8, shade) << 8 | scale(c, shade);
    }

    private static int gray(float shade) { return 0xFF000000 | scale(255, shade) * 0x010101; }
    private static int toward(int c, int to, float k) {
        return channel(c, 16, to >> 16 & 255, k) << 16 | channel(c, 8, to >> 8 & 255, k) << 8 | channel(c, 0, to & 255, k);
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

    private float shadow(float x, float z) {
        x = Mth.clamp(x, 0, 1); z = Mth.clamp(z, 0, 1);
        return Mth.lerp(z, Mth.lerp(x, ao[0], ao[1]), Mth.lerp(x, ao[2], ao[3]));
    }

    private int blend(float x, float z) {
        int[] l = light;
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

    // cada etapa tem o seu sorteio: mudar a quantidade de uma (nivel de detalhe) nao mexe nas outras
    private void reseed(BlockPos pos, int salt) { seed = mix(pos.asLong() * 31 + salt); }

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
