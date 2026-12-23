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
// (15/12) Custa tijolos (4 por tubo + 6 do topo; criativo nao paga) e monta com animacao: uma peca de cada vez, de
// baixo para cima, cada uma com fumacinha branca, particulas de tijolo e som.
// Quebrar QUALQUER parte (lareira, tubo ou topo) desmonta tudo e devolve a lareira e os tijolos gastos (collapse).
// Cancelar o projeto (botao esquerdo) tira a lareira do lugar e devolve ela (Cancel).
@net.neoforged.fml.common.EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class ChimneyBuild {
    private ChimneyBuild() {}

    public static final int MIN = 1, MAX = 24, DEFAULT = 3;
    public static final int BRICKS_PER_PIPE = 4, BRICKS_TOP = 6;
    // (15/12) cada peca: os tijolinhos voam do jogador ate o lugar (PIECE_TICKS) e ai a peca aparece; a proxima comeca
    // STEP_TICKS depois (uma por cima da outra no tempo)
    public static final int STEP_TICKS = 12, PIECE_TICKS = 30;

    // cliente: comeca a animacao dos tijolos voando para a peca em "pos", saindo de "from"
    public record PieceAnim(BlockPos pos, boolean top, double fx, double fy, double fz) implements CustomPacketPayload {
        public static final Type<PieceAnim> TYPE = new Type<>(BinosChristmas.id("chimney_piece"));
        public static final StreamCodec<ByteBuf, PieceAnim> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, PieceAnim::pos, ByteBufCodecs.BOOL, PieceAnim::top,
                ByteBufCodecs.DOUBLE, PieceAnim::fx, ByteBufCodecs.DOUBLE, PieceAnim::fy, ByteBufCodecs.DOUBLE, PieceAnim::fz, PieceAnim::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static int cost(int height) { return BRICKS_PER_PIPE * height + BRICKS_TOP; }

    public static int bricks(net.minecraft.world.entity.player.Player p) { return p.getInventory().countItem(net.minecraft.world.item.Items.BRICK); }

    // obra em andamento: proxima peca a por (de cima para baixo)
    private record Job(ServerLevel level, BlockPos fireplace, int height, java.util.UUID builder, int[] next, long[] at) {}
    private static final java.util.List<Job> JOBS = new java.util.ArrayList<>();
    private record Place(ServerLevel level, BlockPos pos, BlockState state, long when, boolean last, BlockPos fireplace, java.util.UUID builder) {}
    private static final java.util.List<Place> PLACES = new java.util.ArrayList<>();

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
        for (Job j : JOBS) if (j.fireplace.equals(pos)) return;   // ja esta sendo montada
        int need = cost(h);
        if (!p.getAbilities().instabuild) {
            if (bricks(p) < need) {
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("chimney.binoschristmas.no_bricks", need), true);
                return;
            }
            // paga
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize() && need > 0; i++) {
                var st = inv.getItem(i);
                if (!st.is(net.minecraft.world.item.Items.BRICK)) continue;
                int take = Math.min(need, st.getCount());
                st.shrink(take); need -= take;
            }
        }
        JOBS.add(new Job(level, pos.immutable(), h, p.getUUID(), new int[]{1}, new long[]{level.getGameTime() - STEP_TICKS}));
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppingEvent e) { JOBS.clear(); PLACES.clear(); }   // obra pela metade fica como esta

    @net.neoforged.bus.api.SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        // 1) obras: a cada STEP_TICKS manda os tijolos voarem para a proxima peca (de cima para baixo)
        for (var it = JOBS.iterator(); it.hasNext(); ) {
            Job j = it.next();
            ServerLevel level = j.level;
            if (level.getGameTime() < j.at[0] + STEP_TICKS) continue;
            j.at[0] = level.getGameTime();
            int i = j.next[0];
            if (i > j.height + 1 || !(level.getBlockState(j.fireplace).getBlock() instanceof FireplaceBlock)) { it.remove(); continue; }
            BlockPos p = j.fireplace.above(i);
            if (!free(level, p)) { it.remove(); continue; }   // algo entrou no caminho: para ali
            boolean top = i == j.height + 1;
            var who = level.getPlayerByUUID(j.builder);
            net.minecraft.world.phys.Vec3 from = who != null && who.distanceToSqr(p.getCenter()) < 32 * 32
                    ? who.getEyePosition().add(who.getLookAngle().scale(0.4)).add(0, -0.4, 0) : j.fireplace.getCenter().add(0, 0.6, 0);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(p),
                    new PieceAnim(p, top, from.x, from.y, from.z));
            BlockState st = (top ? ChristmasRegistry.CHIMNEY_TOP.get() : ChristmasRegistry.CHIMNEY_PIPE.get()).defaultBlockState();
            PLACES.add(new Place(level, p, st, level.getGameTime() + PIECE_TICKS, top, j.fireplace, j.builder));
            j.next[0] = i + 1;   // (15/12) de baixo para cima
            if (j.next[0] > j.height + 1) it.remove();
        }
        // 2) pecas cujos tijolos ja chegaram: aparece o bloco, com fumacinha, pedacinhos de tijolo e som
        for (var it = PLACES.iterator(); it.hasNext(); ) {
            Place pl = it.next();
            ServerLevel level = pl.level;
            if (level.getGameTime() < pl.when) continue;
            it.remove();
            BlockPos p = pl.pos;
            if (!free(level, p) || !(level.getBlockState(pl.fireplace).getBlock() instanceof FireplaceBlock)) continue;
            level.setBlock(p, pl.state, 3);
            double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, x, y, z, 10, 0.35, 0.35, 0.35, 0.02);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, x, y + 0.3, z, 3, 0.25, 0.2, 0.25, 0.01);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.BRICKS.defaultBlockState()), x, y, z, 12, 0.3, 0.4, 0.3, 0.1);
            boolean top = pl.state.is(ChristmasRegistry.CHIMNEY_TOP.get());
            level.playSound(null, p, top ? SoundEvents.DECORATED_POT_PLACE : SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 0.9f);
            if (pl.last) {
                level.playSound(null, pl.fireplace, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.5f, 1.4f);
                if (level.getPlayerByUUID(pl.builder) instanceof ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.CHIMNEY);   // missao
            }
        }
    }

    public record Cancel(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Cancel> TYPE = new Type<>(BinosChristmas.id("chimney_cancel"));
        public static final StreamCodec<ByteBuf, Cancel> CODEC = BlockPos.STREAM_CODEC.map(Cancel::new, Cancel::pos);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    // cancelou o projeto: a lareira (sem chamine) sai do lugar e volta para o inventario
    public static void onCancel(ServerPlayer p, Cancel m) {
        ServerLevel level = p.serverLevel();
        BlockPos pos = m.pos();
        if (p.distanceToSqr(pos.getCenter()) > 16 * 16 || !level.isLoaded(pos) || !level.mayInteract(p, pos)) return;
        if (!(level.getBlockState(pos).getBlock() instanceof FireplaceBlock) || hasChimney(level, pos)) return;
        for (Job j : JOBS) if (j.fireplace.equals(pos)) return;
        level.removeBlock(pos, false);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
        level.playSound(null, pos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 0.8f, 1f);
        if (!p.getAbilities().instabuild) give(p, new net.minecraft.world.item.ItemStack(ChristmasRegistry.FIREPLACE_ITEM.get()));
    }

    private static void give(net.minecraft.world.entity.player.Player p, net.minecraft.world.item.ItemStack st) {
        if (!p.getInventory().add(st)) p.drop(st, false);
    }

    private static boolean collapsing;

    // quebrou uma parte: acha a lareira embaixo, tira tudo e devolve lareira + tijolos (quem esta no criativo nao ganha nada)
    public static void collapse(Level level, BlockPos broken, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.player.Player who) {
        if (level.isClientSide || collapsing) return;
        BlockPos fp = broken;
        while (!(level.getBlockState(fp).getBlock() instanceof FireplaceBlock)) {
            Block b = level.getBlockState(fp).getBlock();
            if (b != ChristmasRegistry.CHIMNEY_PIPE.get() && b != ChristmasRegistry.CHIMNEY_TOP.get() && !fp.equals(broken)) return;
            fp = fp.below();
            if (broken.getY() - fp.getY() > MAX + 3) return;
        }
        boolean brokeFireplace = fp.equals(broken);
        int pipes = 0; boolean top = false;
        for (int i = 1; i <= MAX + 2; i++) {
            Block b = level.getBlockState(fp.above(i)).getBlock();
            if (b == ChristmasRegistry.CHIMNEY_PIPE.get()) pipes++;
            else { top = b == ChristmasRegistry.CHIMNEY_TOP.get(); break; }
        }
        collapsing = true;
        try {
            for (int i = pipes + (top ? 1 : 0); i >= 1; i--) {
                BlockPos p = fp.above(i);
                // tubo coberto: a cobertura volta (quem nao esta no criativo)
                if ((who == null || !who.getAbilities().instabuild) && level.getBlockEntity(p) instanceof ChimneyPipeBlockEntity be && be.cover() != null)
                    net.minecraft.world.level.block.Block.popResource(level, p, new net.minecraft.world.item.ItemStack(be.cover().getBlock()));
                if (!p.equals(broken)) level.destroyBlock(p, false);
            }
            if (!brokeFireplace) level.destroyBlock(fp, false);
        } finally { collapsing = false; }
        boolean pay = who == null || !who.getAbilities().instabuild;
        if (!pay) return;
        int bricks = pipes * BRICKS_PER_PIPE + (top ? BRICKS_TOP : 0);
        net.minecraft.world.phys.Vec3 at = (who != null ? who.position() : fp.getCenter());
        while (bricks > 0) {
            int n = Math.min(64, bricks); bricks -= n;
            net.minecraft.world.level.block.Block.popResource(level, fp, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BRICK, n));
        }
        // a lareira: quem quebrou a propria lareira ja recebe pelo drop normal dela
        if (!brokeFireplace) net.minecraft.world.level.block.Block.popResource(level, fp, new net.minecraft.world.item.ItemStack(ChristmasRegistry.FIREPLACE_ITEM.get()));
    }

    public static boolean collapsing() { return collapsing; }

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
