package com.bino.binosdistant.lod;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.ConcurrentHashMap;

// Numeros curtos para os blocos que aparecem no terreno distante (o shaderpack precisa saber o que e' cada face).
// Valem so enquanto o jogo esta aberto; no disco cada pedaco guarda os nomes (Section).
public final class Materials {
    private Materials() {}

    public static final int MAX = 4096;
    private static final ConcurrentHashMap<BlockState, Integer> IDS = new ConcurrentHashMap<>();
    private static final BlockState[] STATES = new BlockState[MAX];
    private static int count;

    static final int STONE = id(Blocks.STONE.defaultBlockState());
    static final int WATER = id(Blocks.WATER.defaultBlockState());

    public static int id(BlockState state) {
        Integer i = IDS.get(state);
        return i != null ? i : add(state);
    }

    private static synchronized int add(BlockState state) {
        Integer i = IDS.get(state);
        if (i != null) return i;
        if (count == MAX) return 0;   // shortcut: acima de 4096 blocos diferentes vira pedra; aumentar os bits do Span se acontecer
        STATES[count] = state;
        IDS.put(state, count);
        return count++;
    }

    public static BlockState state(int id) { return STATES[id]; }
}
