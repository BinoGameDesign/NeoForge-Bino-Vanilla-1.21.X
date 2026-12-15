package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// (15/12, pedido do Bino) A chamine se monta sozinha: depois de colocar a lareira, o jogador ve o "projeto" azul
// (ChimneyPlanner, no cliente), escolhe a altura com a rodinha do mouse e confirma; o servidor poe os tubos e o topo.
// Tubo e topo nao existem como item (nem no criativo): so nascem assim. Quebrar a lareira desmonta a chamine.
public final class ChimneyBuild {
    private ChimneyBuild() {}

    public static final int MIN = 1, MAX = 24, DEFAULT = 3;

    public record Build(BlockPos pos, int height) implements CustomPacketPayload {
        public static final Type<Build> TYPE = new Type<>(BinosChristmas.id("chimney_build"));
        public static final StreamCodec<ByteBuf, Build> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Build::pos, ByteBufCodecs.VAR_INT, Build::height, Build::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    // pode montar ali? (ar ou coisa que se substitui, como grama ou neve)
    public static boolean free(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || s.canBeReplaced();
    }

    // ja tem chamine em cima?
    public static boolean hasChimney(Level level, BlockPos fireplace) {
        Block b = level.getBlockState(fireplace.above()).getBlock();
        return b == ChristmasRegistry.CHIMNEY_PIPE.get() || b == ChristmasRegistry.CHIMNEY_TOP.get();
    }

    public static void onBuild(ServerPlayer p, Build m) {
        ServerLevel level = p.serverLevel();
        BlockPos pos = m.pos();
        int h = Math.max(MIN, Math.min(MAX, m.height()));
        if (p.distanceToSqr(pos.getCenter()) > 12 * 12 || !level.isLoaded(pos)) return;
        if (!(level.getBlockState(pos).getBlock() instanceof FireplaceBlock) || hasChimney(level, pos)) return;
        if (!p.mayBuild() || !level.mayInteract(p, pos)) return;
        for (int i = 1; i <= h + 1; i++) if (!free(level, pos.above(i)) || pos.above(i).getY() >= level.getMaxBuildHeight()) return;
        for (int i = 1; i <= h; i++) level.setBlock(pos.above(i), ChristmasRegistry.CHIMNEY_PIPE.get().defaultBlockState(), 3);
        level.setBlock(pos.above(h + 1), ChristmasRegistry.CHIMNEY_TOP.get().defaultBlockState(), 3);
        level.playSound(null, pos.above(h / 2 + 1), SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 0.8f);
        level.playSound(null, pos.above(h + 1), SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 1f, 1f);
    }

    // lareira quebrada: desmonta tubos e topo em cima (nao dropam nada)
    public static void demolish(Level level, BlockPos fireplace) {
        for (int i = 1; i <= MAX + 2; i++) {
            BlockPos p = fireplace.above(i);
            Block b = level.getBlockState(p).getBlock();
            if (b != ChristmasRegistry.CHIMNEY_PIPE.get() && b != ChristmasRegistry.CHIMNEY_TOP.get()) break;
            level.destroyBlock(p, false);
            if (b == ChristmasRegistry.CHIMNEY_TOP.get()) break;
        }
    }
}
