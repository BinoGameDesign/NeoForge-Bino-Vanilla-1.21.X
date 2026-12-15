package com.bino.binoschristmas.golem;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// Vilas da neve: com monstros por perto e pouca protecao, um aldeao monta um Golem de Neve
// (bloco de neve, bloco de neve, abobora, um de cada vez). O golem fica protegendo a vila, sem dono.
// Limites: no maximo 3 golens guardando a regiao, 1 obra por vila a cada 5 minutos (salvo no mundo), 1 obra por vez.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class VillageGolems {
    private VillageGolems() {}

    static final int MAX_GUARDS = 3;
    static final int COOLDOWN = 6000;   // 5 min
    static final int CELL = 64;         // tamanho da "vila" para o limite

    private static final class Job {
        final Villager v; final BlockPos base; final BlockPos center; int t;
        Job(Villager v, BlockPos base, BlockPos center) { this.v = v; this.base = base; this.center = center; }
    }
    private static final List<Job> JOBS = new ArrayList<>();
    private static final Map<BlockPos, BlockPos> PENDING = new HashMap<>();   // pe do golem -> centro da vila

    /** o golem que acabou de nascer aqui foi montado por aldeao? devolve o centro da vila */
    @Nullable
    static BlockPos claim(BlockPos golemPos) {
        for (Iterator<Map.Entry<BlockPos, BlockPos>> it = PENDING.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getKey().distSqr(golemPos) <= 4) { it.remove(); return e.getValue(); }
        }
        return null;
    }

    @SubscribeEvent
    public static void villagerTick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof Villager v) || !(v.level() instanceof ServerLevel lvl)) return;
        if ((v.tickCount + v.getId()) % 100 != 0 || v.isBaby() || v.isSleeping() || !v.isAlive()) return;
        BlockPos at = v.blockPosition();
        if (v.getVillagerData().getType() != VillagerType.SNOW && !lvl.getBiome(at).value().coldEnoughToSnow(at)) return;
        // perigo: monstro perto
        List<Mob> threats = lvl.getEntitiesOfClass(Mob.class, v.getBoundingBox().inflate(16, 6, 16), m -> m instanceof Enemy && m.isAlive());
        if (threats.isEmpty() && lvl.getRaidAt(at) == null) return;
        for (Job j : JOBS) if (j.v == v || j.center.distSqr(at) < CELL * CELL) return;   // ja tem obra aqui
        BlockPos center = center(v);
        // protecao suficiente?
        int guards = lvl.getEntitiesOfClass(SnowGolem.class, v.getBoundingBox().inflate(32, 12, 32),
                g -> { int m = GolemData.of(g).mode; return m == GolemData.VILLAGE || m == GolemData.SENTINEL; }).size();
        if (guards >= MAX_GUARDS) return;
        Cooldowns cd = Cooldowns.get(lvl);
        long cell = cellKey(center);
        if (lvl.getGameTime() - cd.last.getOrDefault(cell, -COOLDOWN * 10L) < COOLDOWN) return;
        BlockPos base = site(lvl, v, threats);
        if (base == null) return;
        cd.last.put(cell, lvl.getGameTime());
        cd.setDirty();
        JOBS.add(new Job(v, base, center));
    }

    private static BlockPos center(Villager v) {
        var b = v.getBrain();
        java.util.Optional<GlobalPos> meet = b.getMemory(MemoryModuleType.MEETING_POINT);
        if (meet.isPresent() && meet.get().dimension() == v.level().dimension()) return meet.get().pos();
        java.util.Optional<GlobalPos> home = b.getMemory(MemoryModuleType.HOME);
        if (home.isPresent() && home.get().dimension() == v.level().dimension()) return home.get().pos();
        return v.blockPosition();
    }

    private static long cellKey(BlockPos p) { return BlockPos.asLong(Math.floorDiv(p.getX(), CELL), 0, Math.floorDiv(p.getZ(), CELL)); }

    // lugar livre do lado do aldeao (3 de altura, chao firme, sem agua), do lado contrario ao dos monstros
    @Nullable
    private static BlockPos site(ServerLevel lvl, Villager v, List<Mob> threats) {
        BlockPos at = v.blockPosition();
        double tx = 0, tz = 0;
        for (Mob m : threats) { tx += m.getX() - v.getX(); tz += m.getZ() - v.getZ(); }
        BlockPos best = null; double bs = -1e9;
        for (Direction d : Direction.Plane.HORIZONTAL) for (int r = 1; r <= 2; r++) for (int dy = -1; dy <= 1; dy++) {
            BlockPos p = at.relative(d, r).above(dy);
            if (!free(lvl, p)) continue;
            double score = -(d.getStepX() * tx + d.getStepZ() * tz) - r;   // de costas para o perigo
            if (score > bs) { bs = score; best = p; }
        }
        return best;
    }

    private static boolean free(ServerLevel lvl, BlockPos p) {
        for (int i = 0; i < 3; i++) {
            BlockState s = lvl.getBlockState(p.above(i));
            if (!(s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty())) return false;
        }
        BlockState below = lvl.getBlockState(p.below());
        return below.isFaceSturdy(lvl, p.below(), Direction.UP) && below.getFluidState().isEmpty();
    }

    // obra: um bloco a cada segundo, o aldeao parado olhando
    @SubscribeEvent
    public static void levelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel lvl) || JOBS.isEmpty()) return;
        for (Iterator<Job> it = JOBS.iterator(); it.hasNext(); ) {
            Job j = it.next();
            if (j.v.level() != lvl) continue;
            if (!j.v.isAlive() || j.v.distanceToSqr(j.base.getX() + 0.5, j.base.getY(), j.base.getZ() + 0.5) > 6 * 6) { undo(lvl, j); it.remove(); continue; }
            j.v.getNavigation().stop();
            j.v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            j.v.getLookControl().setLookAt(j.base.getX() + 0.5, j.base.getY() + 1.0 + Math.min(2, j.t / 20) * 0.5, j.base.getZ() + 0.5);
            int step = j.t / 20;
            if (j.t % 20 == 10) {
                if (step < 2) {
                    BlockPos p = j.base.above(step);
                    if (!free1(lvl, p)) { undo(lvl, j); it.remove(); continue; }
                    put(lvl, p, Blocks.SNOW_BLOCK.defaultBlockState(), j.v);
                } else {
                    BlockPos p = j.base.above(2);
                    if (!free1(lvl, p) || !lvl.getBlockState(j.base).is(Blocks.SNOW_BLOCK) || !lvl.getBlockState(j.base.above()).is(Blocks.SNOW_BLOCK)) {
                        undo(lvl, j); it.remove(); continue;
                    }
                    Direction face = Direction.fromYRot(Math.atan2(j.v.getZ() - (j.base.getZ() + 0.5), j.v.getX() - (j.base.getX() + 0.5)) * 180 / Math.PI - 90);
                    PENDING.put(j.base.immutable(), j.center.immutable());
                    // a abobora em cima: o proprio jogo transforma em golem
                    put(lvl, p, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(CarvedPumpkinBlock.FACING, face), j.v);
                    PENDING.remove(j.base);   // se o jogo nao fez o golem, nao fica pendurado
                    lvl.playSound(null, j.v.getX(), j.v.getY(), j.v.getZ(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, 1f);
                    it.remove();
                    continue;
                }
            }
            j.t++;
        }
    }

    private static boolean free1(ServerLevel lvl, BlockPos p) {
        BlockState s = lvl.getBlockState(p);
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    private static void put(ServerLevel lvl, BlockPos p, BlockState s, Villager v) {
        lvl.setBlockAndUpdate(p, s);
        lvl.playSound(null, p, s.getSoundType(lvl, p, v).getPlaceSound(), SoundSource.NEUTRAL, 1f, 0.9f);
        lvl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.05);
        lvl.sendParticles(ParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.01);
    }

    // obra interrompida: tira os blocos de neve que ja tinha colocado
    private static void undo(ServerLevel lvl, Job j) {
        for (int i = 0; i < 2; i++) if (lvl.getBlockState(j.base.above(i)).is(Blocks.SNOW_BLOCK)) lvl.removeBlock(j.base.above(i), false);
    }

    // ------------------------------------------------------------------ espera entre obras (salva no mundo)

    static final class Cooldowns extends SavedData {
        final Map<Long, Long> last = new HashMap<>();

        static Cooldowns get(ServerLevel lvl) {
            return lvl.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Cooldowns::new, Cooldowns::load, null), "binoschristmas_village_golems");
        }

        static Cooldowns load(CompoundTag tag, HolderLookup.Provider reg) {
            Cooldowns c = new Cooldowns();
            for (Tag t : tag.getList("cells", Tag.TAG_COMPOUND)) {
                CompoundTag ct = (CompoundTag) t;
                c.last.put(ct.getLong("cell"), ct.getLong("time"));
            }
            return c;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
            var list = new net.minecraft.nbt.ListTag();
            for (var e : last.entrySet()) {
                CompoundTag ct = new CompoundTag();
                ct.putLong("cell", e.getKey());
                ct.putLong("time", e.getValue());
                list.add(ct);
            }
            tag.put("cells", list);
            return tag;
        }
    }
}
