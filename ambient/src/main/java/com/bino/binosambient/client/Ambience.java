package com.bino.binosambient.client;

import com.bino.binosambient.AmbientConfig;
import com.bino.binosambient.BinosAmbient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.List;

// Quem nasce, quem some e quando desenhar. Tudo tem teto, entao o peso nao cresce com o tempo de jogo.
@EventBusSubscriber(modid = BinosAmbient.MOD_ID, value = Dist.CLIENT)
public final class Ambience {
    private Ambience() {}

    private static final List<Flock> FLOCKS = new ArrayList<>();
    private static final List<Critter> OTHERS = new ArrayList<>();
    private static ClientLevel world;
    private static int since;   // ticks neste mundo

    static void add(Critter c) { OTHERS.add(c); }

    static boolean night(ClientLevel level) { long t = level.getDayTime() % 24000; return t > 12900 && t < 22900; }

    private static int count(Class<?> kind) { int n = 0; for (Critter c : OTHERS) if (kind.isInstance(c)) n++; return n; }

    private static long crawlers(boolean cave) { return OTHERS.stream().filter(c -> c instanceof Crawler w && w.cave == cave).count(); }

    private static void clear() {
        FLOCKS.clear();
        OTHERS.clear();
        Desert.clear();
        Prints.clear();
        since = 0;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) { clear(); world = mc.level; }
        if (world == null || mc.player == null || mc.isPaused() || !AmbientConfig.loaded()) return;
        ClientLevel level = world;
        Vec3 at = mc.gameRenderer.getMainCamera().getPosition();
        if (AmbientConfig.prints()) Prints.tick(level, mc.player.position()); else Prints.clear();
        if (!level.dimensionType().natural() || !level.dimensionType().hasSkyLight()) return;
        since++;
        Wind.tick(level);
        long time = level.getDayTime() % 24000;
        float rain = level.getRainLevel(1f);
        boolean calm = rain < 0.2f;
        ParticleStatus status = mc.options.particles().get();
        float swarm = status == ParticleStatus.MINIMAL ? 0 : AmbientConfig.swarm() * (status == ParticleStatus.DECREASED ? 0.5f : 1);

        for (Flock f : FLOCKS) {
            f.tick(at, time, rain);
            for (Bird b : f.birds) {
                b.step();
                double far = b.at().subtract(at).horizontalDistanceSqr();
                if (far > 135 * 135) b.gone = true;
            }
        }
        FLOCKS.removeIf(f -> f.birds.stream().allMatch(b -> b.gone));
        for (Critter c : List.copyOf(OTHERS)) {   // copia: um bicho pode criar outro
            c.step();
            if (c.at().distanceToSqr(at) > Mth.square(c.range() * 1.5)) c.gone = true;
        }
        OTHERS.removeIf(c -> c.gone);

        if (AmbientConfig.birds()) birds(mc, level, at, calm); else FLOCKS.clear();
        if (swarm > 0) {
            if (AmbientConfig.insects() && calm) insects(level, at, time, swarm);
            if (AmbientConfig.insects()) cave(level, at, swarm);
            if (AmbientConfig.fireflies() && calm) fireflies(level, at, time, swarm);
            if (AmbientConfig.leaves() && !ModList.get().isLoaded("binoschristmas")) leaves(level, at);
            if (AmbientConfig.desert()) Desert.tick(level, at, count(Tumbleweed.class), Math.min(1, swarm));
        }
        if (AmbientConfig.fish()) fish(level, at, time);
        Soundscape.tick(mc, level, at, calm);
    }

    // ---------------------------------------------------------------- quem nasce
    private static void birds(Minecraft mc, ClientLevel level, Vec3 at, boolean calm) {
        if (!calm || since < 20) return;
        RandomSource r = level.random;
        boolean early = since < 200;   // acabou de entrar: o mundo ja comeca habitado
        double a = r.nextDouble() * Math.PI * 2;
        Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
        // la no alto, um bando de vez em quando: entre um e outro o ceu fica vazio, em media por mais de um minuto
        if (since % 40 == 0 && Ground.loaded(level, at.x, at.z) && r.nextFloat() < 0.03f * AmbientConfig.flocks() && room(true, 1)) {
            Species kind = Species.sky(level, BlockPos.containing(at.x, Ground.top(level, at.x, at.z), at.z), r);
            if (kind != null && !alone(kind)) {
                Vec3 p = at.add(dir.scale(110));
                int ground = Ground.top(level, at.x, at.z);
                if (Ground.loaded(level, p.x, p.z)) ground = Math.max(ground, Ground.top(level, p.x, p.z));   // nao nasce dentro de um morro
                FLOCKS.add(new Flock(level, kind, new Vec3(p.x, ground + kind.passing(), p.z), at, AmbientConfig.flocks(), true));
            }
        }
        if (since % (early ? 8 : 50) != 0 || !early && r.nextFloat() > 0.1f * AmbientConfig.flocks() || !room(false, early ? 1 : 2)) return;
        double d = early ? 22 + r.nextDouble() * 30 : 52 + r.nextDouble() * 28;
        Vec3 p = at.add(dir.scale(d));
        if (!Ground.loaded(level, p.x, p.z)) p = at.add(dir.scale(d = Math.min(d, 36)));
        if (!Ground.loaded(level, p.x, p.z)) return;
        int ground = Ground.top(level, p.x, p.z);
        Species kind = Species.pick(level, BlockPos.containing(p.x, ground, p.z), r);
        if (kind == null || alone(kind)) return;
        Flock f = new Flock(level, kind, new Vec3(p.x, ground + kind.height, p.z), at, AmbientConfig.flocks(), false);
        // de longe ou pelas costas ele pode ja estar pousado; na frente do jogador so chega voando, e de longe
        boolean hidden = d > 48 || Vec3.directionFromRotation(0, mc.gameRenderer.getMainCamera().getYRot()).dot(dir) < 0.2;
        boolean settled = kind.rest != Species.Rest.NONE && hidden && f.settled();
        if (!settled && !hidden) return;
        FLOCKS.add(f);
    }

    private static boolean room(boolean sky, int most) { return FLOCKS.stream().filter(f -> f.sky == sky).count() < Math.max(1, Math.round(most * AmbientConfig.flocks())); }

    /** especies que so tem um bando por vez, e ele ja existe */
    private static boolean alone(Species kind) {
        return (kind == Species.CRANE || kind == Species.OWL || kind.fly == Species.Fly.SOAR) && FLOCKS.stream().anyMatch(f -> f.kind == kind);
    }

    /** aranhas, besouros e centopeias em qualquer face de pedra ou terra sem luz do ceu */
    private static void cave(ClientLevel level, Vec3 at, float swarm) {
        RandomSource r = level.random;
        if (since % 5 != 0 || r.nextFloat() > 0.06f * swarm || crawlers(true) + count(Dangler.class) >= 5 * swarm) return;
        for (int i = 0; i < 12; i++) {
            BlockPos p = BlockPos.containing(at.x + (r.nextDouble() - 0.5) * 32, at.y + (r.nextDouble() - 0.5) * 14, at.z + (r.nextDouble() - 0.5) * 32);
            if (level.getBrightness(LightLayer.SKY, p) > 0 || !Crawler.free(level, p)) continue;
            Direction to = r.nextInt(3) == 0 ? Direction.UP : Direction.getRandom(r);   // o teto conta mais: e' de la que desce a aranha do fio
            for (int k = 0; k < 6 && Crawler.free(level, p.relative(to)); k++) p = p.relative(to);
            BlockState s = level.getBlockState(p.relative(to));
            if (!Crawler.solid(level, p.relative(to)) || !(s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(Tags.Blocks.ORES) || s.is(Tags.Blocks.GRAVELS)
                    || s.is(Tags.Blocks.COBBLESTONES) || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.CALCITE)) || p.distToCenterSqr(at) < 25) continue;
            int kind = r.nextInt(20);
            if (to == Direction.UP && kind < 12) {
                int deep = 0;
                while (deep < 4 && Crawler.free(level, p.below(deep + 1))) deep++;
                if (deep > 1) { add(new Dangler(level, new Vec3(p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5), deep - 0.3)); return; }
            }
            if (kind < 12) add(crawler(level, p, to, "spider", r.nextBoolean() ? "spider_pale" : r.nextBoolean() ? "spider_brown" : "spider_black", 0.28f, 0.05f, true));
            else if (kind < 16) add(crawler(level, p, to, "centipede", "centipede", 0.30f, 0.045f, true));
            else add(crawler(level, p, to, "beetle", "beetle_black", 0.30f, 0.018f, true));
            return;
        }
    }

    /** p = bloco de ar; to = lado onde esta o bloco cheio */
    private static Crawler crawler(ClientLevel level, BlockPos p, Direction to, String model, String look, float scale, float speed, boolean cave) {
        Vec3 n = Crawler.normal(to), d = n.cross(to.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
        return new Crawler(level, new Crawler.Spot(Vec3.atCenterOf(p).add(n.scale(0.5)), to.getOpposite(), Crawler.turned(d, to.getOpposite(), level.random.nextDouble() * 6.28)), model, look, scale, speed, cave);
    }

    /** gafanhotos no capim; joaninhas, besouros e aranhas no chao e nos troncos */
    private static void ground(ClientLevel level, Vec3 at, boolean day, float swarm) {
        RandomSource r = level.random;
        double a = r.nextDouble() * 6.28, d = 4 + r.nextDouble() * 12;
        BlockPos p = BlockPos.containing(at.x + Math.cos(a) * d, 0, at.z + Math.sin(a) * d);
        p = p.atY(Ground.floor(level, p.getX(), p.getZ()));
        Holder<Biome> b = level.getBiome(p);
        if (Math.abs(p.getY() - at.y) > 10 || b.value().coldEnoughToSnow(p) || !Crawler.free(level, p)) return;
        boolean woods = b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA) || b.is(BiomeTags.IS_JUNGLE) || b.is(Tags.Biomes.IS_SWAMP);
        if (day && !woods && r.nextInt(3) > 0) {
            if (count(Grasshopper.class) < 3 * swarm && level.getBlockState(p.below()).is(BlockTags.DIRT) && Crawler.solid(level, p.below()))
                add(new Grasshopper(level, Vec3.atBottomCenterOf(p), b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_BADLANDS)));
            return;
        }
        if (crawlers(false) >= 3 * swarm) return;
        Direction to = Direction.DOWN;
        for (int i = 0; i < 24; i++) {   // um tronco por perto e' melhor: ali o capim nao esconde
            BlockPos q = p.offset(r.nextInt(9) - 4, r.nextInt(3), r.nextInt(9) - 4);
            Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(r);
            if (level.getBlockState(q.relative(side)).is(BlockTags.LOGS) && Crawler.solid(level, q.relative(side)) && Crawler.free(level, q)) { p = q; to = side; break; }
        }
        if (to == Direction.DOWN && !(level.getBlockState(p.below()).is(BlockTags.DIRT) && Crawler.solid(level, p.below()))) return;
        int kind = r.nextInt(10);
        if (kind < (day ? 2 : 6)) add(crawler(level, p, to, "spider", "spider_brown", 0.24f, 0.05f, false));
        else if (day && kind < 6) add(crawler(level, p, to, "beetle", "beetle_ladybug", 0.20f, 0.014f, false));
        else add(crawler(level, p, to, "beetle", woods && r.nextBoolean() ? "beetle_green" : "beetle_black", 0.30f, 0.018f, false));
    }

    private static void insects(ClientLevel level, Vec3 at, long time, float swarm) {
        if (since % 10 != 0) return;
        RandomSource r = level.random;
        boolean day = time < 12200 || time > 23500;
        if (r.nextFloat() < 0.12f * swarm) ground(level, at, day, swarm);
        if (day && count(Butterfly.class) < 4 * swarm) {
            double a = r.nextDouble() * 6.28, d = 7 + r.nextDouble() * 15, x = at.x + Math.cos(a) * d, z = at.z + Math.sin(a) * d;
            BlockPos p = BlockPos.containing(x, Ground.floor(level, x, z), z);
            Holder<Biome> b = level.getBiome(p);
            boolean garden = b.is(Biomes.MEADOW) || b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.SUNFLOWER_PLAINS) || b.is(Biomes.CHERRY_GROVE) || b.is(BiomeTags.IS_JUNGLE);
            if (Math.abs(p.getY() - at.y) < 14 && level.getBlockState(p.below()).is(BlockTags.DIRT) && Butterfly.likes(b, p) && r.nextFloat() < (garden ? 0.25f : 0.06f))
                add(new Butterfly(level, new Vec3(x, p.getY() + 0.8, z), Butterfly.kindFor(b, r), null));
        }
        if (day && time > 1000 && time < 11500 && count(Dragonfly.class) < 2 * swarm && r.nextInt(12) == 0) for (int i = 0; i < 4; i++) {
            double a = r.nextDouble() * 6.28, d = 6 + r.nextDouble() * 18, x = at.x + Math.cos(a) * d, z = at.z + Math.sin(a) * d, w = Ground.water(level, x, z, 1);
            if (Double.isNaN(w) || Math.abs(w - at.y) > 14 || !Butterfly.likes(level.getBiome(BlockPos.containing(x, w, z)), BlockPos.containing(x, w, z))) continue;
            add(new Dragonfly(level, new Vec3(x, w + 0.7, z), w));
            break;
        }
        if (night(level) && count(Butterfly.class) < 3 * swarm && r.nextInt(6) == 0) for (int i = 0; i < 150; i++) {   // mariposas: procura uma luz por perto
            BlockPos p = BlockPos.containing(at.x + (r.nextDouble() - 0.5) * 24, at.y + (r.nextDouble() - 0.4) * 12, at.z + (r.nextDouble() - 0.5) * 24);
            BlockState s = level.getBlockState(p);
            if (s.getLightEmission(level, p) < 10 || !s.getFluidState().isEmpty() || s.is(BlockTags.FIRE)) continue;
            if (!level.canSeeSky(p.above()) && !level.canSeeSky(p.relative(Direction.Plane.HORIZONTAL.getRandomDirection(r)))) continue;
            long here = OTHERS.stream().filter(c -> c instanceof Butterfly b && p.equals(b.lamp)).count();
            if (here > 2 || level.getBiome(p).value().coldEnoughToSnow(p)) continue;
            add(new Butterfly(level, Vec3.atCenterOf(p).add(r.nextGaussian(), 0.8, r.nextGaussian()), "moth", p));
            break;
        }
    }

    private static void fireflies(ClientLevel level, Vec3 at, long time, float swarm) {
        float dusk = Math.min(Mth.clamp((time - 12700) / 1000f, 0, 1), Mth.clamp((22300 - time) / 1500f, 0, 1));
        if (dusk <= 0) return;
        RandomSource r = level.random;
        for (int i = 0; i < 3; i++) {
            double x = at.x + (r.nextDouble() - 0.5) * 46, z = at.z + (r.nextDouble() - 0.5) * 46;
            BlockPos p = BlockPos.containing(x, Ground.floor(level, x, z), z);
            if (Math.abs(p.getY() - at.y) > 14) continue;
            Holder<Biome> b = level.getBiome(p);
            if (!Butterfly.likes(b, p) || b.is(BiomeTags.IS_SAVANNA)) continue;
            boolean swamp = b.is(Tags.Biomes.IS_SWAMP), wet = level.getFluidState(p.below()).is(FluidTags.WATER);
            if (wet ? !swamp : !level.getBlockState(p.below()).is(BlockTags.DIRT)) continue;
            float chance = swamp ? 0.08f : b.is(BiomeTags.IS_JUNGLE) || b.is(Biomes.CHERRY_GROVE) || b.is(Biomes.FLOWER_FOREST) ? 0.04f : 0.02f;
            if (r.nextFloat() > chance * dusk * swarm) continue;
            int c = swamp ? 0xC6FF4E : b.is(BiomeTags.IS_JUNGLE) ? 0x9CFF6C : b.is(BiomeTags.IS_FOREST) ? 0xE2F458 : 0xFFE25C;
            Motes.firefly(level, x, p.getY() + 0.4 + r.nextDouble() * 1.5, z, c);
        }
    }

    private static void leaves(ClientLevel level, Vec3 at) {
        RandomSource r = level.random;
        for (int i = 0; i < 40; i++) {
            BlockPos p = BlockPos.containing(at.x + (r.nextDouble() - 0.5) * 32, at.y + r.nextDouble() * 16 - 3, at.z + (r.nextDouble() - 0.5) * 32);
            if (level.getBlockState(p).getBlock() instanceof LeavesBlock && r.nextFloat() < 0.06f + Wind.strength * 0.4f) Motes.leaf(level, p, 0, 0, false);
        }
    }

    private static void fish(ClientLevel level, Vec3 at, long time) {
        RandomSource r = level.random;
        boolean feeding = time > 11500 && time < 13800 || time > 22500 || time < 1500;   // sobem para comer ao amanhecer e ao anoitecer
        if (r.nextInt(feeding ? 300 : 900) != 0) return;
        for (int i = 0; i < 8; i++) {
            double a = r.nextDouble() * 6.28, d = 7 + r.nextDouble() * 26, x = at.x + Math.cos(a) * d, z = at.z + Math.sin(a) * d;
            if (!Ground.loaded(level, x, z)) continue;
            double w = Ground.water(level, x, z, 2);
            if (Double.isNaN(w) || Math.abs(w - at.y) > 24) continue;
            Holder<Biome> b = level.getBiome(BlockPos.containing(x, w, z));
            add(new Fish(level, x, w, z, b.is(Biomes.WARM_OCEAN) || b.is(BiomeTags.IS_JUNGLE) || b.is(Biomes.MANGROVE_SWAMP) ? "tropical"
                    : (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_TAIGA) || b.is(Tags.Biomes.IS_COLD_OVERWORLD)) && r.nextBoolean() ? "salmon" : "silver"));
            return;
        }
    }

    // ---------------------------------------------------------------- desenho
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        boolean bodies = e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES, prints = e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS;
        Minecraft mc = Minecraft.getInstance();
        if (!bodies && !prints || mc.level == null || mc.level != world) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 cam = e.getCamera().getPosition();
        if (prints) { Prints.draw(e.getPoseStack(), buffers, cam, world); return; }
        float pt = mc.isPaused() ? 1 : e.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Flock f : FLOCKS) for (Bird b : f.birds) b.draw(e.getPoseStack(), buffers, cam, e.getFrustum(), pt);
        for (Critter c : OTHERS) c.draw(e.getPoseStack(), buffers, cam, e.getFrustum(), pt);
        buffers.endLastBatch();
    }
}
