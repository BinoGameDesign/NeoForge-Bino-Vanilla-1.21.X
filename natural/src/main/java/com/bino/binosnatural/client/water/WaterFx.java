package com.bino.binosnatural.client.water;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.NaturalParticles;
import com.bino.binosnatural.water.Currents;
import com.bino.binosnatural.water.FlowField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

// Vida na agua (26/12): respingo e espuma nas quedas e curvas, folhas, galhos e bolhas descendo com a correnteza.
// A cada tick sorteia pontos em volta da camera. Nos riachos a conta usa so o FlowField (sem procurar blocos), por isso
// alcanca as cachoeiras de longe.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class WaterFx {
    private WaterFx() {}

    private static final int TRIES = 140, NONE = Short.MIN_VALUE;

    /** correnteza de um chunk que acabou de chegar: guarda e refaz o desenho da agua dele */
    public static void receive(Currents.Packet p) {
        if (p.data().length != 768) return;
        FlowField f = new FlowField(p.data());
        Currents.CLIENT.put(ChunkPos.asLong(p.x(), p.z()), f);
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int c = 0; c < 256; c++) {
            if (f.flow(c) == null) continue;
            low = Math.min(low, f.surface(c));
            high = Math.max(high, f.surface(c));
        }
        for (int s = low >> 4; low <= high && s <= high >> 4; s++) Minecraft.getInstance().levelRenderer.setSectionDirty(p.x(), s, p.z());
    }

    @SubscribeEvent
    public static void onUnload(ChunkEvent.Unload e) {
        if (e.getLevel().isClientSide()) Currents.CLIENT.remove(e.getChunk().getPos().toLong());
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) Currents.CLIENT.clear();
    }

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(NaturalParticles.WATER_SPRAY.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new WaterMote(l, x, y, z, vx, vy, vz, WaterMote.Kind.SPRAY, s));
        e.registerSpriteSet(NaturalParticles.WATER_FOAM.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new WaterMote(l, x, y, z, vx, vy, vz, WaterMote.Kind.FOAM, s));
        e.registerSpriteSet(NaturalParticles.WATER_BUBBLE.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new WaterMote(l, x, y, z, vx, vy, vz, WaterMote.Kind.BUBBLE, s));
        e.registerSpriteSet(NaturalParticles.WATER_LEAF.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new WaterMote(l, x, y, z, vx, vy, vz, WaterMote.Kind.LEAF, s));
        e.registerSpriteSet(NaturalParticles.WATER_TWIG.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new WaterMote(l, x, y, z, vx, vy, vz, WaterMote.Kind.TWIG, s));
    }

    static int surface(int x, int z) {
        FlowField f = Currents.CLIENT.get(ChunkPos.asLong(x >> 4, z >> 4));
        return f == null ? NONE : f.surface(FlowField.column(x, z));
    }

    static Vec3 flow(int x, int z) {
        FlowField f = Currents.CLIENT.get(ChunkPos.asLong(x >> 4, z >> 4));
        return f == null ? null : f.flow(FlowField.column(x, z));
    }

    /** altura da superficie de verdade, contando a agua que passa por cima do riacho; NaN se a agua sumiu */
    static double top(ClientLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        FluidState s = level.getFluidState(p);
        if (!s.is(Fluids.WATER) && !s.is(Fluids.FLOWING_WATER)) return Double.NaN;
        for (int i = 0; i < 3; i++) {
            FluidState up = level.getFluidState(p.setY(y + 1));
            if (up.isEmpty()) break;
            s = up;
            y++;
        }
        return y + s.getOwnHeight();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) return;
        boolean spray = NaturalConfig.spray(), debris = NaturalConfig.debris();
        ParticleStatus amount = mc.options.particles().get();
        if (!spray && !debris || amount == ParticleStatus.MINIMAL) return;
        int tries = amount == ParticleStatus.DECREASED ? TRIES / 2 : TRIES;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = level.random;
        double range = NaturalConfig.sprayRange();
        if (!Currents.CLIENT.isEmpty()) for (int i = 0; i < tries; i++) {
            double a = r.nextDouble() * Math.PI * 2, dist = range * r.nextDouble();   // mais pontos perto
            int x = Mth.floor(cam.x + Math.cos(a) * dist), z = Mth.floor(cam.z + Math.sin(a) * dist), y = surface(x, z);
            if (y == NONE || Math.abs(y - cam.y) > range) continue;
            column(mc, level, r, x, y, z, dist, spray, debris);
        }
        if (spray && NaturalConfig.vanillaSpray()) for (int i = 0; i < tries * 8; i++) {
            BlockPos p = BlockPos.containing(cam.x + (r.nextDouble() - 0.5) * 36, cam.y + (r.nextDouble() - 0.5) * 24, cam.z + (r.nextDouble() - 0.5) * 36);
            FluidState s = level.getFluidState(p);
            if (!s.is(Fluids.FLOWING_WATER) || !s.getValue(FlowingFluid.FALLING) || surface(p.getX(), p.getZ()) != NONE) continue;
            FluidState under = level.getFluidState(p.below());
            if (under.is(Fluids.FLOWING_WATER) && under.getValue(FlowingFluid.FALLING) || under.isEmpty() && level.isEmptyBlock(p.below())) continue;
            int high = 1;
            while (high < 12 && !level.getFluidState(p.above(high)).isEmpty()) high++;
            splash(mc, r, p.getX() + 0.5, p.getY() + 0.15, p.getZ() + 0.5, 0, 0, high);
        }
    }

    private static void column(Minecraft mc, ClientLevel level, RandomSource r, int x, int y, int z, double dist, boolean spray, boolean debris) {
        Vec3 flow = flow(x, z);
        Direction from = null;
        int drop = 0;
        boolean wall = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int n = surface(x + d.getStepX(), z + d.getStepZ());
            if (n == NONE) wall |= flow != null && flow.x * d.getStepX() + flow.z * d.getStepZ() > 0.55 * flow.length();
            else if (n - y > drop) { drop = n - y; from = d; }
        }
        if (drop > 0) {
            // longe, so as quedas grandes
            if (!spray || dist > 24 && drop < 3) return;
            double top = dist > 24 ? y + 0.9 : top(level, x, y, z);
            if (Double.isNaN(top)) return;
            // o pe da queda fica no nivel de baixo, mesmo com a agua escorrendo por cima
            splash(mc, r, x + 0.5 + from.getStepX() * 0.35, Math.min(top, y + 1.2), z + 0.5 + from.getStepZ() * 0.35, -from.getStepX(), -from.getStepZ(), drop);
            if (dist < 20 && r.nextInt(40) == 0)
                level.playLocalSound(x + 0.5, y + 1, z + 0.5, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, Math.min(1, 0.35f + drop * 0.1f), 0.8f + r.nextFloat() * 0.5f, false);
            return;
        }
        if (dist > 40) return;
        float roll = r.nextFloat();
        SimpleParticleType type = null;
        if (flow != null && debris && roll < 0.012f) type = roll < 0.009f ? NaturalParticles.WATER_LEAF.get() : NaturalParticles.WATER_TWIG.get();
        else if (spray && roll > (wall ? 0.75f : bend(x, z, flow) ? 0.85f : 0.995f)) type = NaturalParticles.WATER_FOAM.get();
        else if (spray && roll > 0.5f && roll < 0.51f) type = NaturalParticles.WATER_BUBBLE.get();
        if (type == null) return;
        double px = x + r.nextDouble(), pz = z + r.nextDouble(), top = top(level, x, y, z);
        if (Double.isNaN(top)) return;
        Particle p = mc.particleEngine.createParticle(type, px, top + 0.02, pz, 0, 0, 0);
        if (p == null || type != NaturalParticles.WATER_LEAF.get()) return;
        int c = BiomeColors.getAverageFoliageColor(level, new BlockPos(x, y, z));
        float light = 0.75f + r.nextFloat() * 0.3f, dry = r.nextFloat() < 0.3f ? 1.5f : 1;   // algumas folhas secas
        p.setColor(Math.min(1, (c >> 16 & 255) / 255f * light * dry), (c >> 8 & 255) / 255f * light, (c & 255) / 255f * light / dry);
    }

    /** a correnteza vira aqui (curva fechada ou encontro de dois riachos)? */
    private static boolean bend(int x, int z, Vec3 flow) {
        if (flow == null) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Vec3 n = flow(x + d.getStepX() * 2, z + d.getStepZ() * 2);
            if (n != null && n.dot(flow) < 0.75 * n.length() * flow.length()) return true;
        }
        return false;
    }

    /** pe de uma queda de `high` blocos; dx, dz = para onde a agua sai */
    private static void splash(Minecraft mc, RandomSource r, double x, double y, double z, int dx, int dz, int high) {
        double force = Math.min(1, high / 8.0);
        for (int i = 0; i < 1 + high / 3 && i < 4; i++)
            mc.particleEngine.createParticle(NaturalParticles.WATER_SPRAY.get(), x + (r.nextDouble() - 0.5) * 0.9, y + 0.1, z + (r.nextDouble() - 0.5) * 0.9,
                    dx * (0.03 + force * 0.05) + r.nextGaussian() * 0.02, 0.05 + force * 0.14 + r.nextDouble() * 0.04, dz * (0.03 + force * 0.05) + r.nextGaussian() * 0.02);
        if (r.nextInt(3) == 0) mc.particleEngine.createParticle(NaturalParticles.WATER_FOAM.get(), x + dx * 0.5 + (r.nextDouble() - 0.5) * 0.7, y + 0.02, z + dz * 0.5 + (r.nextDouble() - 0.5) * 0.7, 0, 0, 0);
    }
}
