package com.bino.binosvanillaplus.thirst;

import com.bino.binosvanillaplus.BinosVanillaMod;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Calor guardado em comodo fechado (15/12, pedido do Bino).
//  - Comodo fechado: a partir do pe do jogador, o ar e percorrido bloco a bloco (ate 500). Se chegar num lugar que ve o
//    ceu (porta aberta para fora, janela sem vidro, buraco no teto), nao e fechado. Porta/alcapao/portao fechados = parede.
//  - Com fogo dentro (lareira, fogueira, fornalha, lava, fogo...), o comodo vai esquentando: ~95% em 3 min.
//    Comodo grande chega a menos calor que um pequeno.
//  - Apagou: esfria devagar, metade do calor em ~4,5 min (com paredes de pedra num comodo medio).
//    Paredes de la/madeira/neve seguram mais; vidro segura menos; comodo maior esfria mais devagar.
//  - Abriu para fora (a busca chega no ceu) estando dentro do comodo que tinha calor: perde 3x mais rapido.
//  - Leve: a busca roda a cada 5 s por jogador, so quando ele esta coberto; o calor e um numero por comodo (conta simples).
//    Comodos sem ninguem por 10 min sao esquecidos (voltam a temperatura de fora).
//  - Entra na temperatura do Vanilla+ (Temperature.ambient): vale o maior entre o calor da fonte perto e o do comodo.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID)
public final class RoomHeat {
    private RoomHeat() {}

    public static final int MAX_CELLS = 500, SCAN_EVERY = 100;
    public static final float WARM_TAU = 60f;                 // s (95% em ~3 min)
    public static final float HALF_LIFE = 270f;               // s (4,5 min) com paredes de pedra, comodo medio
    public static final float OPEN_LEAK = 3f;
    public static final long FORGET = 12000L;                 // 10 min sem ninguem

    private static final TagKey<Block> HEAT_SOURCES = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "heat_sources"));

    static final class Room {
        final LongOpenHashSet cells;
        int size;
        float insulation, source, warm;
        boolean open;
        long lastStep, lastSeen;
        Room(LongOpenHashSet cells) { this.cells = cells; }
    }

    private static final Map<ResourceKey<Level>, Map<Long, Room>> ROOMS = new HashMap<>();
    private static final Map<UUID, Room> CURRENT = new HashMap<>();

    /** calor guardado (°C a mais) no comodo onde o jogador esta; 0 se nao esta num comodo */
    public static float warmth(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if ((p.tickCount + p.getId()) % SCAN_EVERY < 20 || !CURRENT.containsKey(p.getUUID())) scan(p, level, now);
        Room r = CURRENT.get(p.getUUID());
        if (r == null) return 0f;
        step(r, now);
        return r.warm;
    }

    private static void step(Room r, long now) {
        float dt = r.lastStep == 0 ? 0f : Math.min(600f, (now - r.lastStep) / 20f);
        r.lastStep = now;
        r.lastSeen = now;
        if (dt <= 0f) return;
        float target = r.open ? 0f : r.source * sizeFactor(r.size);
        if (target > r.warm) {
            r.warm += (target - r.warm) * (1f - (float) Math.exp(-dt / WARM_TAU));
        } else {
            float half = HALF_LIFE * r.insulation * (float) Math.max(0.8, Math.min(1.4, Math.sqrt(r.size / 120.0)));
            if (r.open) half /= OPEN_LEAK;
            r.warm = target + (r.warm - target) * (float) Math.pow(0.5, dt / half);
            if (r.warm < 0.05f) r.warm = 0f;
        }
    }

    private static float sizeFactor(int size) { return (float) Math.max(0.45, Math.min(1.0, Math.sqrt(150.0 / Math.max(1, size)))); }

    private static void scan(ServerPlayer p, ServerLevel level, long now) {
        Map<Long, Room> rooms = ROOMS.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        if (now % 1200 == 0) rooms.values().removeIf(r -> now - r.lastSeen > FORGET);
        BlockPos start = p.blockPosition();
        if (!passable(level, start)) start = start.above();
        Room prev = CURRENT.get(p.getUUID());
        if (level.canSeeSky(start) || !passable(level, start)) { leak(p, prev, start); return; }
        // percorre o ar do comodo
        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        long s0 = start.asLong();
        seen.add(s0);
        queue.enqueue(s0);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        float insSum = 0f, best = 0f, extra = 0f;
        int walls = 0;
        LongOpenHashSet wallSeen = new LongOpenHashSet();
        boolean open = false;
        while (!queue.isEmpty()) {
            long c = queue.dequeueLong();
            BlockPos cp = BlockPos.of(c);
            if (level.canSeeSky(cp) || Math.abs(cp.getY() - start.getY()) > 10) { open = true; break; }
            float h = heat(level.getBlockState(cp));   // tocha, fogo... ficam no ar
            if (h > 0) { if (h > best) { extra += best * 0.25f; best = h; } else extra += h * 0.25f; }
            for (Direction d : Direction.values()) {
                m.setWithOffset(cp, d);
                long n = m.asLong();
                if (seen.contains(n) || wallSeen.contains(n)) continue;
                if (!level.isLoaded(m)) { open = true; break; }
                BlockState st = level.getBlockState(m);
                if (passable(st)) {
                    if (seen.size() >= MAX_CELLS) { open = true; break; }
                    seen.add(n);
                    queue.enqueue(n);
                } else {
                    wallSeen.add(n);
                    walls++;
                    insSum += insulation(st);
                    float wh = heat(st);   // lareira, fogueira, fornalha... sao "parede"
                    if (wh > 0) { if (wh > best) { extra += best * 0.25f; best = wh; } else extra += wh * 0.25f; }
                }
            }
            if (open) break;
        }
        if (open) { leak(p, prev, start); return; }
        long key = Long.MAX_VALUE;
        for (long c : seen) if (c < key) key = c;
        Room r = rooms.get(key);
        if (r == null) {
            r = new Room(seen);
            // comodo mudou (bloco colocado/quebrado): herda o calor do antigo em que o jogador estava
            if (prev != null && prev.cells.contains(start.asLong())) { r.warm = prev.warm; r.lastStep = prev.lastStep; }
            rooms.put(key, r);
        } else {
            r.cells.clear();
            r.cells.addAll(seen);
        }
        r.size = seen.size();
        r.insulation = walls == 0 ? 1f : insSum / walls;
        r.source = Math.min(16f, best + Math.min(4f, extra));
        r.open = false;
        r.lastSeen = now;
        CURRENT.put(p.getUUID(), r);
    }

    // saiu do comodo ou abriu para fora: se ainda esta dentro do comodo que tinha calor, ele vaza 3x mais rapido
    private static void leak(ServerPlayer p, @Nullable Room prev, BlockPos at) {
        if (prev != null && prev.cells.contains(at.asLong()) && prev.warm > 0.05f) {
            prev.open = true;
            return;
        }
        CURRENT.remove(p.getUUID());
    }

    private static boolean passable(Level level, BlockPos p) { return passable(level.getBlockState(p)); }

    // ar passa: sem colisao (ar, plantas, tocha, neve fina...) ou porta/alcapao/portao abertos. Liquido nao conta como ar.
    private static boolean passable(BlockState s) {
        if (s.isAir()) return true;
        Block b = s.getBlock();
        if (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock)
            return s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN);
        if (!s.getFluidState().isEmpty()) return false;
        if (s.is(Tags.Blocks.GLASS_PANES) || s.is(Blocks.IRON_BARS)) return false;
        return s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    // quanto a parede segura o calor (1 = pedra)
    private static float insulation(BlockState s) {
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS)) return 1.6f;
        if (s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.PACKED_ICE)) return 1.4f;   // iglu
        if (s.is(BlockTags.PLANKS) || s.is(BlockTags.LOGS) || s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_TRAPDOORS)
                || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_STAIRS)) return 1.3f;
        if (s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES)) return 0.6f;
        return 1f;
    }

    // calor que a fonte segura no comodo (°C a mais, comodo pequeno)
    private static float heat(BlockState s) {
        if (s.isAir()) return 0f;
        boolean lit = !s.hasProperty(BlockStateProperties.LIT) || s.getValue(BlockStateProperties.LIT);
        if (s.is(HEAT_SOURCES)) return lit ? 14f : 0f;                     // lareira do Christmas+
        if (s.getBlock() instanceof CampfireBlock) return lit ? 10f : 0f;
        if (s.getFluidState().is(FluidTags.LAVA)) return 10f;
        if (s.getBlock() instanceof AbstractFurnaceBlock) return lit ? 6f : 0f;
        if (s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)) return 6f;
        if (s.is(Blocks.MAGMA_BLOCK)) return 2f;
        if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN)) return 0.5f;
        return 0f;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) { CURRENT.remove(e.getEntity().getUUID()); }

    @SubscribeEvent
    public static void onChangeDim(PlayerEvent.PlayerChangedDimensionEvent e) { CURRENT.remove(e.getEntity().getUUID()); }

}
