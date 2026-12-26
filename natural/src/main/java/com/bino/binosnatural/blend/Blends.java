package com.bino.binosnatural.blend;

import com.bino.binosnatural.BinosNatural;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

// Transicao entre blocos naturais (26/12; ideia do Better Blending, codigo nosso). O pincel marca o bloco; a marca fica
// guardada no chunk e vai para o cliente, que mistura as beiradas (client/blend/BlendModel). O bloco em si nao muda.
@EventBusSubscriber(modid = BinosNatural.MOD_ID)
public final class Blends {
    private Blends() {}

    // shortcut: so blocos do jogo; bloco de outro mod entra aqui e a textura dele em BlendSprites.TEXTURES
    public static final Set<Block> NATURAL = Set.of(
            Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PODZOL, Blocks.MYCELIUM, Blocks.MOSS_BLOCK,
            Blocks.MUD, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.CLAY,
            Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF, Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK,
            Blocks.DEEPSLATE, Blocks.MOSSY_COBBLESTONE, Blocks.SANDSTONE, Blocks.RED_SANDSTONE,
            Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.BROWN_TERRACOTTA,
            Blocks.RED_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.BLUE_ICE,
            Blocks.NETHERRACK, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.SOUL_SAND, Blocks.SOUL_SOIL,
            Blocks.BASALT, Blocks.SMOOTH_BASALT, Blocks.BLACKSTONE, Blocks.END_STONE);

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BinosNatural.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BinosNatural.MOD_ID);
    public static final DeferredItem<Item> BRUSH = ITEMS.registerItem("transition_brush", BlendBrushItem::new, new Item.Properties().stacksTo(1));
    private static final Supplier<AttachmentType<IntSet>> MARKS = ATTACHMENTS.register("blend_marks", () -> AttachmentType.<IntSet>builder(() -> new IntOpenHashSet())
            .serialize(Codec.INT_STREAM.xmap(s -> new IntOpenHashSet(s.toArray()), IntSet::intStream), s -> !s.isEmpty()).build());

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        ATTACHMENTS.register(bus);
    }

    /** marcas de um chunk no cliente; o conjunto nunca muda depois de publicado (as threads que montam os chunks leem) */
    public record Marks(IntSet set, int minY, int maxY) {}
    public static final Map<Long, Marks> CLIENT = new ConcurrentHashMap<>();

    public record Packet(int x, int z, List<Integer> marks) implements CustomPacketPayload {
        public static final Type<Packet> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "blend_marks"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Packet> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Packet::x, ByteBufCodecs.INT, Packet::z, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Packet::marks, Packet::new);
        @Override public Type<Packet> type() { return TYPE; }

        static Packet of(LevelChunk c) { return new Packet(c.getPos().x, c.getPos().z, List.copyOf(c.getData(MARKS))); }
    }

    /** posicao dentro do chunk num numero so */
    public static int pack(BlockPos p) { return p.getY() << 8 | (p.getZ() & 15) << 4 | p.getX() & 15; }

    public static boolean marked(Level level, BlockPos p) {
        if (level.isClientSide) {
            Marks m = CLIENT.get(ChunkPos.asLong(p));
            return m != null && m.set.contains(pack(p));
        }
        IntSet s = level.getChunkAt(p).getExistingDataOrNull(MARKS);
        return s != null && s.contains(pack(p));
    }

    private static final Set<LevelChunk> CHANGED = new HashSet<>();   // enviados uma vez por tick, por mais blocos que mudem

    static void set(ServerLevel level, BlockPos p, boolean on) {
        if (marked(level, p) == on) return;
        LevelChunk c = level.getChunkAt(p);
        if (on) c.getData(MARKS).add(pack(p)); else c.getData(MARKS).remove(pack(p));
        c.setUnsaved(true);
        CHANGED.add(c);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        for (LevelChunk c : CHANGED) PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) c.getLevel(), c.getPos(), Packet.of(c));
        CHANGED.clear();
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent e) { CHANGED.clear(); }

    @SubscribeEvent
    public static void onSent(ChunkWatchEvent.Sent e) {
        IntSet s = e.getChunk().getExistingDataOrNull(MARKS);
        if (s != null && !s.isEmpty()) PacketDistributor.sendToPlayer(e.getPlayer(), Packet.of(e.getChunk()));
    }

    // bloco novo no lugar de um pintado comeca sem transicao
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel level) set(level, e.getPos(), false);
    }

    @SubscribeEvent
    public static void onTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
            e.insertAfter(Items.BRUSH.getDefaultInstance(), BRUSH.toStack(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }
}
