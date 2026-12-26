package com.bino.binosnatural.water;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

// A correnteza (26/12). CurrentMixin troca a direcao da agua parada pela do FlowField: o jogo ja sabe empurrar barco,
// item e jogador e desenhar a agua andando a partir dela.
@EventBusSubscriber(modid = BinosNatural.MOD_ID)
public final class Currents {
    private Currents() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BinosNatural.MOD_ID);
    static final Supplier<AttachmentType<FlowField>> FLOW = ATTACHMENTS.register("water_flow", () -> AttachmentType.builder(FlowField::empty).serialize(FlowField.CODEC).build());

    /** o que o cliente recebeu; lido tambem pelas threads que montam os chunks */
    public static final Map<Long, FlowField> CLIENT = new ConcurrentHashMap<>();

    public record Packet(int x, int z, byte[] data) implements CustomPacketPayload {
        public static final Type<Packet> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "water_flow"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Packet> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Packet::x, ByteBufCodecs.INT, Packet::z, ByteBufCodecs.byteArray(768), Packet::data, Packet::new);
        @Override public Type<Packet> type() { return TYPE; }
    }

    private static FlowField field(BlockGetter g, int x, int z) {
        if (g instanceof ServerLevel level) {
            LevelChunk c = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            return c == null ? null : c.getExistingDataOrNull(FLOW);
        }
        return CLIENT.get(ChunkPos.asLong(x >> 4, z >> 4));
    }

    /** correnteza neste bloco de agua, ou null */
    public static Vec3 at(BlockGetter g, BlockPos p) {
        FlowField f = field(g, p.getX(), p.getZ());
        if (f == null) return null;
        int c = FlowField.column(p.getX(), p.getZ()), top = f.surface(c);
        return p.getY() <= top && p.getY() > top - FlowField.DEEP ? f.flow(c) : null;
    }

    private static int surface(BlockGetter g, int x, int z) {
        FlowField f = field(g, x, z);
        return f == null ? FlowField.NONE : f.surface(FlowField.column(x, z));
    }

    @SubscribeEvent
    public static void onSent(ChunkWatchEvent.Sent e) {
        FlowField f = e.getChunk().getExistingDataOrNull(FLOW);
        if (f != null) PacketDistributor.sendToPlayer(e.getPlayer(), new Packet(e.getPos().x, e.getPos().z, f.data()));
    }

    // Agua infinita na beira de um degrau: numa beirada em diagonal o jogo criaria uma fonte nova no degrau de baixo, e
    // outra na frente dela, ate cobrir o riacho inteiro. As fontes da beirada nao contam para criar outras.
    @SubscribeEvent
    public static void onSource(CreateFluidSourceEvent e) {
        BlockPos p = e.getPos();
        if (surface(e.getLevel(), p.getX(), p.getZ()) != p.getY()) return;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int y = surface(e.getLevel(), p.getX() + d.getStepX(), p.getZ() + d.getStepZ());
            if (y != FlowField.NONE && y < p.getY()) { e.setCanConvert(false); return; }
        }
    }

    // item boiando quase nao tem atrito: sem limite, num rio comprido ele passaria de 8 blocos por segundo
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post e) {
        if (e.getEntity() instanceof Boat boat && boat.isInWater() && boat.isControlledByLocalInstance()) {   // um pouco alem do empurrao do jogo
            Vec3 flow = at(boat.level(), boat.blockPosition());
            if (flow != null) boat.setDeltaMovement(boat.getDeltaMovement().add(flow.scale(0.006)));
            return;
        }
        if (!(e.getEntity() instanceof ItemEntity item) || !item.isInWater()) return;
        Vec3 v = item.getDeltaMovement();
        double speed = v.horizontalDistance();
        if (speed > 0.18 && at(item.level(), item.blockPosition()) != null) item.setDeltaMovement(v.x * 0.18 / speed, v.y, v.z * 0.18 / speed);
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent e) { Hydrology.clear(); }

    /** a agua que passa por cima de um riacho nao sai para a margem */
    public static boolean spills(Level level, BlockPos from, Direction to) {
        int y = surface(level, from.getX(), from.getZ());
        return y != FlowField.NONE && from.getY() > y && surface(level, from.getX() + to.getStepX(), from.getZ() + to.getStepZ()) == FlowField.NONE;
    }

    /** um barco no meio de uma queda: ate 3 blocos de agua acima dele, sobe boiando em vez de afundar */
    public static boolean smallFall(Level level, BlockPos p) {
        if (!NaturalConfig.boatsClimb()) return false;
        for (int i = 1; i <= 4; i++) if (level.getFluidState(p.above(i)).isEmpty()) return true;
        return false;
    }
}
