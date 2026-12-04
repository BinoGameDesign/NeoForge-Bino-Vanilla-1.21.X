package com.bino.binoschristmas.present;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

// Embrulho do presente: cor do papel, desenho (estampa) e cor dele, cor da fita. Cores = indice do corante (0-15).
public record Wrap(int paper, int pattern, int patternColor, int ribbon) {
    public static final Wrap DEFAULT = new Wrap(14, 1, 0, 4);   // papel vermelho com listras brancas e fita amarela
    public static final String[] PATTERNS = {"plain", "stripes", "dots", "stars", "checks", "snow", "zigzag"};

    public static final Codec<Wrap> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("paper").forGetter(Wrap::paper),
            Codec.INT.fieldOf("pattern").forGetter(Wrap::pattern),
            Codec.INT.fieldOf("pattern_color").forGetter(Wrap::patternColor),
            Codec.INT.fieldOf("ribbon").forGetter(Wrap::ribbon)).apply(i, Wrap::new));

    public static final StreamCodec<ByteBuf, Wrap> STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Wrap::paper, ByteBufCodecs.VAR_INT, Wrap::pattern,
            ByteBufCodecs.VAR_INT, Wrap::patternColor, ByteBufCodecs.VAR_INT, Wrap::ribbon, Wrap::new);

    public Wrap clamp() {
        return new Wrap(c(paper), Math.floorMod(pattern, PATTERNS.length), c(patternColor), c(ribbon));
    }

    private static int c(int v) { return Math.floorMod(v, 16); }
}
