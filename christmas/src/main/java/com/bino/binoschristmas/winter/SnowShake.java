package com.bino.binoschristmas.winter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.Map;

// Neve caindo das arvores e telhados (16/12, pedido do Bino):
//  - bater num tronco ou nas folhas: a neve da copa cai (some 1-2 camadas de neve de cima das folhas, se tiver)
//    e quem esta embaixo (raio 2,5) fica com neve na cabeca e nos ombros;
//  - abrir porta, alcapao ou portao com neve no telhado em cima: um punhado de neve cai na frente (raio 1,5).
// So num lugar frio com neve por perto. A mesma arvore/porta so solta neve de novo depois de 20 s.
@EventBusSubscriber(modid = WinterGate.MODID)
public final class SnowShake {
    private SnowShake() {}

    private static final Map<Long, Long> COOLDOWN = new HashMap<>();

    @SubscribeEvent
    public static void onHit(PlayerInteractEvent.LeftClickBlock e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !WinterGate.active() || e.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        BlockState s = level.getBlockState(e.getPos());
        if (!s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES)) return;
        shakeTree(level, e.getPos());
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !WinterGate.active()) return;
        BlockState s = level.getBlockState(e.getPos());
        if (!(s.getBlock() instanceof DoorBlock) && !(s.getBlock() instanceof TrapDoorBlock) && !(s.getBlock() instanceof FenceGateBlock)) return;
        BlockPos base = s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER ? e.getPos().below() : e.getPos();
        // neve no telhado logo em cima (ate 4 blocos acima da porta, na coluna dela ou na de fora)
        for (BlockPos col : new BlockPos[]{base.relative(e.getEntity().getDirection().getOpposite()), base}) {   // primeiro do lado de quem abre (fora)
            BlockPos snow = snowAbove(level, col.above(2), 4);
            if (snow == null) continue;
            if (!ready(level, col)) return;
            BlockPos fall = col;
            burst(level, fall.getX() + 0.5, snow.getY() + 0.1, fall.getZ() + 0.5, fall.getY(), 0.8, 30);
            hit(level, fall, 1.5, 0.22f);
            return;
        }
    }

    static void shakeTree(ServerLevel level, BlockPos hitPos) {
        if (!level.getBiome(hitPos).value().coldEnoughToSnow(hitPos) && !ColdSnap.active()) return;
        // copa: procura folhas com neve em cima numa coluna 5x5 acima do golpe (ate 14 blocos)
        int found = 0;
        double sumX = 0, sumZ = 0, topY = hitPos.getY();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            BlockPos snow = snowAbove(level, hitPos.offset(dx, 0, dz), 14);
            if (snow == null || !level.getBlockState(snow.below()).is(BlockTags.LEAVES)) continue;
            found++;
            sumX += snow.getX() + 0.5; sumZ += snow.getZ() + 0.5; topY = Math.max(topY, snow.getY());
            // tira um pouco da neve de cima das folhas
            BlockState st = level.getBlockState(snow);
            if (st.is(Blocks.SNOW)) {
                int l = st.getValue(SnowLayerBlock.LAYERS) - 1 - level.random.nextInt(2);
                if (l <= 0) level.removeBlock(snow, false); else level.setBlockAndUpdate(snow, st.setValue(SnowLayerBlock.LAYERS, l));
            }
        }
        boolean snowing = level.isRaining() && level.getBiome(hitPos).value().getPrecipitationAt(hitPos) == net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
        if (found == 0 && !snowing) return;
        if (!ready(level, hitPos)) return;
        double cx = found > 0 ? sumX / found : hitPos.getX() + 0.5, cz = found > 0 ? sumZ / found : hitPos.getZ() + 0.5;
        burst(level, cx, topY, cz, hitPos.getY() - 1, 2.2, 40 + found * 12);
        hit(level, BlockPos.containing(cx, hitPos.getY(), cz), 2.5, 0.12f + Math.min(0.2f, found * 0.03f));
    }

    // a neve mais alta da coluna (camada, bloco de neve ou neve acumulada) a ate "up" blocos acima
    static BlockPos snowAbove(ServerLevel level, BlockPos from, int up) {
        for (int i = 0; i <= up; i++) {
            BlockPos p = from.above(i);
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.SNOW) || s.is(BlockTags.SNOW) && !s.is(Blocks.POWDER_SNOW)) {
                BlockPos top = p;
                while (level.getBlockState(top.above()).is(Blocks.SNOW) || level.getBlockState(top.above()).is(BlockTags.SNOW)) top = top.above();
                if (level.getBlockState(top.above()).isAir()) return top;
            }
        }
        return null;
    }

    static boolean ready(ServerLevel level, BlockPos p) {
        long key = p.asLong(), now = level.getGameTime();
        Long last = COOLDOWN.get(key);
        if (last != null && now - last < 400) return false;
        if (COOLDOWN.size() > 512) COOLDOWN.clear();
        COOLDOWN.put(key, now);
        return true;
    }

    // cortina de neve caindo do alto ate o chao
    static void burst(ServerLevel level, double x, double top, double z, double ground, double spread, int count) {
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SNOW_BLOCK.defaultBlockState());
        for (double y = top; y > ground; y -= 1.0) {
            level.sendParticles(dust, x, y, z, Math.max(2, count / 8), spread * 0.5, 0.4, spread * 0.5, 0);
            level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, Math.max(1, count / 12), spread * 0.5, 0.4, spread * 0.5, 0.02);
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, ground + 1.2, z, count, spread * 0.6, 0.6, spread * 0.6, 0.05);
        level.playSound(null, x, top, z, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 1.0f, 0.6f);
        level.playSound(null, x, ground + 1, z, SoundEvents.SNOW_FALL, SoundSource.BLOCKS, 1.2f, 0.7f);
    }

    // quem esta embaixo fica com neve no corpo
    static void hit(ServerLevel level, BlockPos at, double r, float amount) {
        AABB box = new AABB(at).inflate(r, 2, r);
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            com.bino.binoschristmas.coat.SnowCoat.dump(le, amount);
            if (le instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Secrets.SNOW_SHOWER);   // missao secreta
        }
    }
}
