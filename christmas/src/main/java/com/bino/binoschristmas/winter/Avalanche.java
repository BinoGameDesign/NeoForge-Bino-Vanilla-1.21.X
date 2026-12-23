package com.bino.binoschristmas.winter;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// Avalanche (16/12, pedido do Bino): barulho forte (explosao, raio, chifre de cabra) perto de uma encosta coberta de
// neve solta a neve morro abaixo. Precisa de pelo menos 14 colunas de neve funda (3+ camadas, bloco de neve, neve
// acumulada ou em po) em encosta inclinada, ate 20 blocos e no maximo 4 abaixo do barulho.
// A neve sai de cima para baixo em onda (~2 s), cada pedaco vira um bloco caindo jogado morro abaixo; machuca quem
// pega (ate 12) e para como neve acumulada (derrete com calor). Ronco grave + nuvem de neve. 5 min de folga por area.
@EventBusSubscriber(modid = WinterGate.MODID)
public final class Avalanche {
    private Avalanche() {}

    static final int RADIUS = 20, MIN_COLUMNS = 14, MAX_BLOCKS = 140;
    record Slide(long at, BlockPos pos, Vec3 dir) {}
    private static final List<Slide> QUEUE = new ArrayList<>();
    private static final Map<Long, Long> COOLDOWN = new HashMap<>();

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel l) trigger(l, BlockPos.containing(e.getExplosion().center()));
    }

    @SubscribeEvent
    public static void onLightning(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof LightningBolt b && e.getLevel() instanceof ServerLevel l) trigger(l, b.blockPosition());
    }

    @SubscribeEvent
    public static void onHorn(PlayerInteractEvent.RightClickItem e) {
        if (e.getItemStack().is(Items.GOAT_HORN) && e.getEntity() instanceof ServerPlayer p && !p.getCooldowns().isOnCooldown(Items.GOAT_HORN))
            trigger(p.serverLevel(), p.blockPosition());
    }

    static void trigger(ServerLevel level, BlockPos at) {
        if (!WinterGate.active()) return;
        long area = BlockPos.asLong(at.getX() >> 5, 0, at.getZ() >> 5), now = level.getGameTime();
        Long last = COOLDOWN.get(area);
        if (last != null && now - last < 6000) return;
        List<BlockPos> cols = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) for (int dz = -RADIUS; dz <= RADIUS; dz++) {
            if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, at.offset(dx, 0, dz));
            BlockPos snow = deepSnow(level, top);
            if (snow == null || snow.getY() < at.getY() - 4) continue;
            if (slope(level, snow) == null) continue;
            cols.add(snow);
        }
        if (cols.size() < MIN_COLUMNS) return;
        COOLDOWN.put(area, now);
        if (COOLDOWN.size() > 256) COOLDOWN.clear();
        cols.sort((a, b) -> b.getY() - a.getY());   // de cima para baixo
        int maxY = cols.get(0).getY(), minY = cols.get(cols.size() - 1).getY(), n = 0;
        for (BlockPos c : cols) {
            if (n >= MAX_BLOCKS) break;
            long delay = 5 + (long) ((maxY - c.getY()) / (double) Math.max(1, maxY - minY) * 40) + level.random.nextInt(6);
            QUEUE.add(new Slide(now + delay, c, slope(level, c)));
            n++;
        }
        level.playSound(null, at, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 4f, 0.45f);
        for (net.minecraft.server.level.ServerPlayer sp : level.players())   // missao secreta: estar perto quando ela desce
            if (sp.blockPosition().distSqr(at) < 24 * 24) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Secrets.AVALANCHE);
        level.playSound(null, cols.get(0), SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 4f, 0.5f);
    }

    // neve funda no alto da coluna: camada de 3+, bloco de neve, neve acumulada ou neve em po
    static BlockPos deepSnow(ServerLevel level, BlockPos top) {
        for (BlockPos p : new BlockPos[]{top, top.below()}) {
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.SNOW) && s.getValue(SnowLayerBlock.LAYERS) >= 3) return p;
            if (s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW) || s.is(ChristmasRegistry.DRIFT_SNOW.get())) return p;
        }
        return null;
    }

    // direcao morro abaixo (para o vizinho mais baixo a 2 blocos), ou null se e plano
    static Vec3 slope(ServerLevel level, BlockPos p) {
        int best = 0; Vec3 dir = null;
        for (int[] d : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
            int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX() + d[0], p.getZ() + d[1]);
            int drop = p.getY() + 1 - h;
            if (drop >= 2 && drop > best) { best = drop; dir = new Vec3(d[0], 0, d[1]).normalize(); }
        }
        return dir;
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || QUEUE.isEmpty()) return;
        long now = level.getGameTime();
        for (Iterator<Slide> it = QUEUE.iterator(); it.hasNext(); ) {
            Slide s = it.next();
            if (s.at > now) continue;
            it.remove();
            if (!level.isLoaded(s.pos)) continue;
            BlockState st = level.getBlockState(s.pos);
            if (deepSnow(level, s.pos) == null) continue;
            // o bloco de cima sai rolando (e o de baixo dele tambem, se for neve funda: avalanche grossa)
            launch(level, s.pos, st.is(Blocks.SNOW) ? ChristmasRegistry.DRIFT_SNOW.get().defaultBlockState() : st, s.dir);
            BlockPos under = s.pos.below();
            if (level.random.nextFloat() < 0.5f && (level.getBlockState(under).is(Blocks.SNOW_BLOCK) || level.getBlockState(under).is(ChristmasRegistry.DRIFT_SNOW.get())))
                launch(level, under, level.getBlockState(under), s.dir);
            level.sendParticles(ParticleTypes.SNOWFLAKE, s.pos.getX() + 0.5, s.pos.getY() + 0.8, s.pos.getZ() + 0.5, 12, 0.6, 0.4, 0.6, 0.08);
            level.sendParticles(ParticleTypes.CLOUD, s.pos.getX() + 0.5, s.pos.getY() + 0.6, s.pos.getZ() + 0.5, 3, 0.5, 0.3, 0.5, 0.02);
            if (level.random.nextInt(8) == 0) level.playSound(null, s.pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 2f, 0.4f + level.random.nextFloat() * 0.2f);
        }
    }

    static void launch(ServerLevel level, BlockPos pos, BlockState as, Vec3 dir) {
        level.setBlock(pos, as, 2);   // a camada vira bloco (neve acumulada) para cair inteira
        FallingBlockEntity f = FallingBlockEntity.fall(level, pos, as);
        f.setHurtsEntities(1.5f, 12);
        f.disableDrop();
        double sp = 0.35 + level.random.nextDouble() * 0.25;
        f.setDeltaMovement(dir.x * sp, 0.15 + level.random.nextDouble() * 0.1, dir.z * sp);
    }
}
