package com.bino.binoschristmas.missions;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.chimney.FireplaceBlock;
import io.netty.buffer.ByteBuf;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.WrittenBookContent;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Missoes de Natal: aba "Natal" nas conquistas do jogo (data/binoschristmas/advancement/christmas).
// (23/12, pedido do Bino) 4 capitulos em ordem, como as semanas do Advento. Cada capitulo fecha com uma conquista de meta
// (chapter_N) e uma carta do Papai Noel com a dica do proximo, que cai na lareira acesa mais perto (ate 15 blocos).
// Missao feita antes do capitulo abrir fica guardada e conta quando ele abre.
// Cada missao tem o criterio "done" (impossible), dado pelo codigo; recompensas no JSON.
// A ultima, "Noite Feliz": com o capitulo 4 fechado, dormir com a lareira acesa (ate 16 blocos da cama) enquanto neva
// -> a camera olha para o ceu e o treno passa voando (SantaNight, no cliente) e aparece um presente com a bengala doce.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class Missions {
    private Missions() {}

    public static final String FIRST_SNOW = "first_snow", WARM_HANDS = "warm_hands", GOLEM = "snow_friend", REINDEER = "reindeer_friend",
            LIGHTS = "lights", LIGHTS_STREET = "lights_street", TREE = "christmas_tree", FIREPLACE = "warm_home", CHIMNEY = "chimney",
            PRESENT = "wrapped", DELIVERY = "chimney_delivery", NEIGHBOR = "merry_neighbor", CAROLS = "carols",
            SLEIGH = "sleigh_ride", TEAM = "full_team", RED_NOSE = "red_nose", SKY = "open_sky",
            FINAL = "silent_night", COOKIE = "gingerbread", ZIPLINE = "zipline";
    public static final List<List<String>> CHAPTERS = List.of(
            List.of(FIRST_SNOW, WARM_HANDS, GOLEM, REINDEER),
            List.of(LIGHTS, TREE, FIREPLACE, CHIMNEY),
            List.of(PRESENT, DELIVERY, NEIGHBOR, CAROLS),
            List.of(SLEIGH, TEAM, RED_NOSE, SKY));
    public static final int STREET_CABLES = 15, LETTER_MODEL = 1225;
    static final String PERSISTED = "PlayerPersisted", EARLY = "binoschristmas_early", LETTERS = "binoschristmas_letters",
            CABLES = "binoschristmas_cables", LAST_DONE = "binoschristmas_phase4_done";

    // (23/12, desenho do Bino) a fase vem ANTES das missoes: phase_N abre a fase N (a 1 abre sozinha, criterio tick)
    // e as 4 missoes saem dela. Fechar as 4 abre a phase_N+1; fechar a fase 4 abre a Noite Feliz.
    public static String chapter(int n) { return "phase_" + n; }   // n = 1..4

    /** capitulo (1..4) da missao, ou 0 se ela esta fora dos capitulos */
    static int chapterOf(String name) {
        for (int i = 0; i < CHAPTERS.size(); i++) if (CHAPTERS.get(i).contains(name)) return i + 1;
        return 0;
    }

    public static boolean unlocked(ServerPlayer p, int chapter) { return chapter <= 1 || done(p, chapter(chapter)); }

    public static boolean phaseDone(ServerPlayer p, int ch) {
        for (String m : CHAPTERS.get(ch - 1)) if (!done(p, m)) return false;
        return true;
    }

    public static void award(ServerPlayer p, String name) {
        int ch = chapterOf(name);
        if (ch > 0 && !unlocked(p, ch)) {   // capitulo ainda fechado: guarda para quando abrir
            CompoundTag d = persisted(p);
            ListTag early = d.getList(EARLY, Tag.TAG_STRING);
            if (!early.contains(StringTag.valueOf(name))) early.add(StringTag.valueOf(name));
            d.put(EARLY, early);
            p.getPersistentData().put(PERSISTED, d);
            return;
        }
        grant(p, name);
        if (ch > 0) checkChapter(p, ch);
    }

    static void grant(ServerPlayer p, String name) {
        AdvancementHolder a = p.server.getAdvancements().get(BinosChristmas.id("christmas/" + name));
        if (a != null) p.getAdvancements().award(a, "done");
    }

    static void checkChapter(ServerPlayer p, int ch) {
        boolean last = ch >= CHAPTERS.size();
        CompoundTag f = persisted(p);
        if (last ? f.getBoolean(LAST_DONE) : done(p, chapter(ch + 1))) return;
        if (!phaseDone(p, ch)) return;
        letter(p, ch);
        if (last) { f.putBoolean(LAST_DONE, true); p.getPersistentData().put(PERSISTED, f); return; }
        grant(p, chapter(ch + 1));
        // abriu o proximo: conta o que ja tinha sido feito antes
        CompoundTag d = persisted(p);
        ListTag early = d.getList(EARLY, Tag.TAG_STRING);
        List<String> next = CHAPTERS.get(ch);
        for (int i = early.size() - 1; i >= 0; i--) if (next.contains(early.getString(i))) { grant(p, early.getString(i)); early.remove(i); }
        d.put(EARLY, early);
        p.getPersistentData().put(PERSISTED, d);
        checkChapter(p, ch + 1);
    }

    public static boolean done(ServerPlayer p, String name) {
        AdvancementHolder a = p.server.getAdvancements().get(BinosChristmas.id("christmas/" + name));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }

    static CompoundTag persisted(ServerPlayer p) { return p.getPersistentData().getCompound(PERSISTED); }   // guardado mesmo depois de morrer

    /** Que Haja Luz! e, aos 15 cabos, Rua Iluminada */
    public static void cableHung(ServerPlayer p) {
        award(p, LIGHTS);
        CompoundTag d = persisted(p);
        int n = d.getInt(CABLES) + 1;
        d.putInt(CABLES, n);
        p.getPersistentData().put(PERSISTED, d);
        if (n >= STREET_CABLES && unlocked(p, 2)) grant(p, LIGHTS_STREET);
    }

    // ------------------------------------------------------------------ cartas do Papai Noel

    /** carta do fim do capitulo: a do 1 vai para o inventario (ainda nao ha lareira); as outras caem na lareira acesa mais perto */
    static void letter(ServerPlayer p, int ch) {
        if (ch == 1) { giveOrDrop(p, letterItem(ch)); return; }
        BlockPos fire = litFireplace(p.serverLevel(), p.blockPosition(), 15);
        if (fire != null) { dropInFireplace(p.serverLevel(), fire, letterItem(ch)); return; }
        CompoundTag d = persisted(p);   // sem lareira por perto: espera
        ListTag l = d.getList(LETTERS, Tag.TAG_INT);
        l.add(IntTag.valueOf(ch));
        d.put(LETTERS, l);
        p.getPersistentData().put(PERSISTED, d);
    }

    static void giveOrDrop(ServerPlayer p, ItemStack s) { if (!p.getInventory().add(s)) p.drop(s, false); }

    public static ItemStack letterItem(int ch) { return letter(Component.translatable("letter.binoschristmas.chapter_" + ch)); }

    /** carta do Papai Noel: livro escrito de uma pagina */
    public static ItemStack letter(Component page) {
        ItemStack s = new ItemStack(Items.WRITTEN_BOOK);
        s.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Carta do Papai Noel"), "Papai Noel", 0, List.of(Filterable.passThrough(page)), true));
        s.set(DataComponents.CUSTOM_NAME, Component.translatable("letter.binoschristmas.title"));
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(LETTER_MODEL));   // envelope (override no written_book.json)
        return s;
    }

    /** a carta (ou presente) desce pela lareira: aparece na frente dela com fuligem, brilho e som */
    static void dropInFireplace(ServerLevel level, BlockPos fire, ItemStack s) {
        BlockState st = level.getBlockState(fire);
        Direction f = st.hasProperty(FireplaceBlock.FACING) ? st.getValue(FireplaceBlock.FACING) : Direction.NORTH;
        BlockPos at = fire.relative(f);
        // arremesso: cai uns 2 blocos adiante
        ItemEntity it = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, s, f.getStepX() * 0.18, 0.2, f.getStepZ() * 0.18);
        it.setPickUpDelay(10);
        it.setUnlimitedLifetime();
        level.addFreshEntity(it);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 8, 0.2, 0.2, 0.2, 0.01);
        level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.02);
        level.playSound(null, at, SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 1f, 1f);
        level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    // ------------------------------------------------------------------ missoes vistas a cada segundo

    static void checkEachSecond(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos at = p.blockPosition();
        if (level.isRaining() && level.canSeeSky(at) && level.getBiome(at).value().getPrecipitationAt(at) == Biome.Precipitation.SNOW)
            award(p, FIRST_SNOW);
        if (p.getVehicle() instanceof SleighEntity s) {
            if (s.reindeer().size() >= 5) award(p, TEAM);
            if (s.flying()) award(p, SKY);
        }
        if (!level.getEntitiesOfClass(ReindeerEntity.class, p.getBoundingBox().inflate(24), ReindeerEntity::isRudolph).isEmpty())
            award(p, RED_NOSE);
        Secrets.checkEachSecond(p);
        CompoundTag d = persisted(p);   // cartas esperando uma lareira acesa
        ListTag l = d.getList(LETTERS, Tag.TAG_INT);
        if (l.isEmpty()) return;
        BlockPos fire = litFireplace(level, at, 15);
        if (fire == null) return;
        for (int i = 0; i < l.size(); i++) dropInFireplace(level, fire, letterItem(l.getInt(i)));
        d.remove(LETTERS);
        p.getPersistentData().put(PERSISTED, d);
    }

    // ------------------------------------------------------------------ a noite final

    record Night(long end, BlockPos fire) {}
    private static final Map<UUID, Night> NIGHTS = new HashMap<>();
    public static final int SCENE_TICKS = 200;

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Night n = NIGHTS.get(p.getUUID());
        if (n != null && p.serverLevel().getGameTime() >= n.end) { NIGHTS.remove(p.getUUID()); deliver(p, n.fire); return; }
        if (n == null && p.tickCount % 20 == 0) checkEachSecond(p);
        if (n != null || !p.isSleeping() || p.getSleepTimer() != 10) return;
        if (done(p, FINAL) || !phaseDone(p, CHAPTERS.size())) return;
        BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
        ServerLevel level = p.serverLevel();
        boolean snowing = level.isRaining() && level.getBiome(bed).value().getPrecipitationAt(bed) == Biome.Precipitation.SNOW;
        if (!snowing) return;
        BlockPos fire = litFireplace(level, bed, 16);
        if (fire == null) return;
        NIGHTS.put(p.getUUID(), new Night(level.getGameTime() + SCENE_TICKS, fire));
        PacketDistributor.sendToPlayer(p, new Scene(fire));
    }

    /** lareira acesa mais perto, ate r blocos (4 para cima e para baixo) */
    static BlockPos litFireplace(ServerLevel level, BlockPos from, int r) {
        BlockPos best = null;
        for (BlockPos q : BlockPos.betweenClosed(from.offset(-r, -4, -r), from.offset(r, 4, r))) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof FireplaceBlock && s.getValue(FireplaceBlock.LIT) && (best == null || q.distSqr(from) < best.distSqr(from)))
                best = q.immutable();
        }
        return best;
    }

    // presente na frente da lareira, com a bengala doce dentro
    static void deliver(ServerPlayer p, BlockPos fire) {
        ItemStack gift = new ItemStack(ChristmasRegistry.PRESENT_ITEM.get());
        gift.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(ChristmasRegistry.CANDY_CANE.get()))));
        dropInFireplace(p.serverLevel(), fire, gift);
        p.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, fire.getX() + 0.5, fire.getY() + 1.2, fire.getZ() + 0.5, 40, 0.5, 0.6, 0.5, 0.02);
        award(p, FINAL);
    }

    public record Scene(BlockPos fire) implements CustomPacketPayload {
        public static final Type<Scene> TYPE = new Type<>(BinosChristmas.id("santa_night"));
        public static final StreamCodec<ByteBuf, Scene> CODEC = BlockPos.STREAM_CODEC.map(Scene::new, Scene::fire);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
