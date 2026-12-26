package com.bino.binosnatural.water;

import com.mojang.serialization.Codec;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.nio.ByteBuffer;

// Para onde a agua corre em cada coluna do chunk e em que altura ela esta (26/12). Fica guardado no chunk e vai para o
// cliente: os blocos continuam sendo agua do jogo, entao baldes, shaderpacks e outros mods nao estranham nada.
//  data: 256 bytes de direcao (6 bits de angulo, 2 de forca; 0 = parada) + 256 alturas de 2 bytes
public record FlowField(byte[] data) {
    static final int NONE = Short.MIN_VALUE, DEEP = 8;
    public static final Codec<FlowField> CODEC = Codec.BYTE_BUFFER.xmap(b -> {
        byte[] a = new byte[768];
        b.duplicate().get(a, 0, Math.min(768, b.remaining()));
        return new FlowField(a);
    }, f -> ByteBuffer.wrap(f.data));
    // o jogo empurra barco, item e bicho sempre igual, mas o jogador na medida deste tamanho: 1 = agua corrente do jogo
    private static final double[] PUSH = {0, 1.05, 1.4, 2.1};
    private static final Vec3[] FLOWS = new Vec3[256];

    static {
        for (int i = 64; i < 256; i++) {
            double a = (i & 63) * Math.PI / 32, s = PUSH[i >> 6];
            FLOWS[i] = new Vec3(Math.cos(a) * s, 0, Math.sin(a) * s);
        }
    }

    static FlowField empty() {
        FlowField f = new FlowField(new byte[768]);
        for (int i = 0; i < 256; i++) f.set(i, (byte) 0, NONE);
        return f;
    }

    /** strength: 1 = rio largo, 2 = riacho, 3 = descida */
    static byte pack(double dx, double dz, int strength) {
        return (byte) (strength << 6 | (int) Math.round(Mth.atan2(dz, dx) * 32 / Math.PI) & 63);
    }

    void set(int column, byte flow, int y) {
        data[column] = flow;
        data[256 + column * 2] = (byte) (y >> 8);
        data[257 + column * 2] = (byte) y;
    }

    public static int column(int x, int z) { return x & 15 | (z & 15) << 4; }
    /** y do bloco de cima da agua, ou NONE */
    public int surface(int column) { return data[256 + column * 2] << 8 | data[257 + column * 2] & 255; }
    public boolean has(int column) { return surface(column) != NONE; }
    /** correnteza (tamanho em PUSH), ou null se parada */
    public Vec3 flow(int column) { return FLOWS[data[column] & 255]; }
}
