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

// Missoes de Natal (16/12, pedido do Bino): aba "Natal" nas conquistas do jogo (data/binoschristmas/advancement/christmas).
// Cada missao tem o criterio "done" (impossible), dado pelo codigo quando o jogador faz a coisa; recompensa no JSON.
// A ultima, "Noite Feliz": com todas as outras feitas, dormir com a lareira acesa (ate 16 blocos da cama) enquanto neva
// -> a camera olha para o ceu e o treno passa voando com 4 renas velhas e o Rudolph na frente (SantaNight, no cliente)
// e, no fim, aparece um presente na frente da lareira (com a bengala doce dentro).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class Missions {
    private Missions() {}

    public static final String LIGHTS = "lights", GOLEM = "snow_friend", SLEIGH = "sleigh_ride",
            FIREPLACE = "warm_home", PRESENT = "wrapped", CAROLS = "carols", FINAL = "silent_night";
    public static final List<String> ALL = List.of(LIGHTS, GOLEM, SLEIGH, FIREPLACE, PRESENT, CAROLS);   // (16/12) sem biscoito e tirolesa: precisam da bengala, que vem no fim

    public static void award(ServerPlayer p, String name) {
        AdvancementHolder a = p.server.getAdvancements().get(BinosChristmas.id("christmas/" + name));
        if (a != null) p.getAdvancements().award(a, "done");
    }

    public static boolean done(ServerPlayer p, String name) {
        AdvancementHolder a = p.server.getAdvancements().get(BinosChristmas.id("christmas/" + name));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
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
        if (n != null || !p.isSleeping() || p.getSleepTimer() != 10) return;
        if (done(p, FINAL)) return;
        for (String m : ALL) if (!done(p, m)) return;
        BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
        ServerLevel level = p.serverLevel();
        boolean snowing = level.isRaining() && level.getBiome(bed).value().getPrecipitationAt(bed) == Biome.Precipitation.SNOW;
        if (!snowing) return;
        BlockPos fire = litFireplace(level, bed);
        if (fire == null) return;
        NIGHTS.put(p.getUUID(), new Night(level.getGameTime() + SCENE_TICKS, fire));
        PacketDistributor.sendToPlayer(p, new Scene(fire));
    }

    static BlockPos litFireplace(ServerLevel level, BlockPos bed) {
        for (BlockPos q : BlockPos.betweenClosed(bed.offset(-16, -4, -16), bed.offset(16, 4, 16))) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof FireplaceBlock && s.getValue(FireplaceBlock.LIT)) return q.immutable();
        }
        return null;
    }

    // presente na frente da lareira, com a bengala doce dentro
    static void deliver(ServerPlayer p, BlockPos fire) {
        ServerLevel level = p.serverLevel();
        BlockState s = level.getBlockState(fire);
        Direction f = s.hasProperty(FireplaceBlock.FACING) ? s.getValue(FireplaceBlock.FACING) : Direction.NORTH;
        BlockPos at = fire.relative(f);
        ItemStack gift = new ItemStack(ChristmasRegistry.PRESENT_ITEM.get());
        gift.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(ChristmasRegistry.CANDY_CANE.get()))));
        ItemEntity it = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, gift, 0, 0, 0);
        it.setPickUpDelay(10);
        it.setUnlimitedLifetime();
        level.addFreshEntity(it);
        level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 30, 0.4, 0.4, 0.4, 0.02);
        level.sendParticles(ParticleTypes.SNOWFLAKE, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 40, 0.5, 0.6, 0.5, 0.02);
        level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.2f);
        award(p, FINAL);
    }

    public record Scene(BlockPos fire) implements CustomPacketPayload {
        public static final Type<Scene> TYPE = new Type<>(BinosChristmas.id("santa_night"));
        public static final StreamCodec<ByteBuf, Scene> CODEC = BlockPos.STREAM_CODEC.map(Scene::new, Scene::fire);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
