package com.bino.binoschristmas.krampus;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

// Invocacao (cranio do Rudolph em cima de 2 blocos de neve), as mensagens da cena e a protecao de quem esta assistindo.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class KrampusEvents {
    private KrampusEvents() {}
    static final int OPEN_RADIUS = 7, OPEN_HEIGHT = 5;   // area aberta de 15 blocos, 5 de altura
    static final float MAX_BLOCKED = 0.12f;               // um pedaco disso pode estar ocupado (uma arvore, um desnivel)

    /** o cranio acabou de ser colocado em "skull" */
    public static void placed(ServerLevel level, BlockPos skull, @Nullable LivingEntity by) {
        if (by == null || !level.getBlockState(skull.below()).is(Blocks.SNOW_BLOCK) || !level.getBlockState(skull.below(2)).is(Blocks.SNOW_BLOCK)) return;
        BlockPos base = skull.below(2);
        String no = level.getDifficulty() == Difficulty.PEACEFUL ? "peaceful" : !open(level, base) ? "no_space" : null;
        if (no != null) {
            if (by instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("message.binoschristmas.krampus." + no), true);
            return;
        }
        KrampusEntity k = ChristmasRegistry.KRAMPUS.get().create(level);
        if (k == null) return;
        for (int i = 0; i < 3; i++) level.setBlock(base.above(i), Blocks.AIR.defaultBlockState(), 3);
        float yaw = by.getYRot() + 180f;
        k.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, yaw, 0);
        k.yBodyRot = k.yBodyRotO = k.yHeadRot = k.yHeadRotO = yaw;
        k.start(KrampusEntity.Act.ARRIVAL);
        level.addFreshEntity(k);
        k.showScene();
    }

    private static boolean open(ServerLevel level, BlockPos base) {
        int all = 0, blocked = 0;
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-OPEN_RADIUS, 0, -OPEN_RADIUS), base.offset(OPEN_RADIUS, OPEN_HEIGHT - 1, OPEN_RADIUS))) {
            int x = p.getX() - base.getX(), z = p.getZ() - base.getZ();
            if (x * x + z * z > OPEN_RADIUS * OPEN_RADIUS || x == 0 && z == 0) continue;
            all++;
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) blocked++;
        }
        return blocked <= all * MAX_BLOCKED;
    }

    @SubscribeEvent
    public static void protect(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (!p.serverLevel().getEntitiesOfClass(KrampusEntity.class, p.getBoundingBox().inflate(KrampusEntity.SCENE_RANGE + 8), k -> k.protects(p)).isEmpty()) e.setCanceled(true);
    }

    public static void handleSkip(ServerPlayer p, Skip m) { if (p.level().getEntity(m.id) instanceof KrampusEntity k) k.skip(p); }

    /** servidor -> cliente: assista a cena (a acao que ele esta fazendo diz qual) */
    public record Scene(int id) implements CustomPacketPayload {
        public static final Type<Scene> TYPE = new Type<>(BinosChristmas.id("krampus_scene"));
        public static final StreamCodec<ByteBuf, Scene> CODEC = ByteBufCodecs.VAR_INT.map(Scene::new, Scene::id);
        @Override public Type<Scene> type() { return TYPE; }
    }
    /** cliente -> servidor: pulou a cena (volta a levar dano) */
    public record Skip(int id) implements CustomPacketPayload {
        public static final Type<Skip> TYPE = new Type<>(BinosChristmas.id("krampus_skip"));
        public static final StreamCodec<ByteBuf, Skip> CODEC = ByteBufCodecs.VAR_INT.map(Skip::new, Skip::id);
        @Override public Type<Skip> type() { return TYPE; }
    }
}
