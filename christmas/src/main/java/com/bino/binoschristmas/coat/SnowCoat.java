package com.bino.binoschristmas.coat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

// Neve grudada no corpo do jogador e dos mobs (16/12, pedido do Bino; ideia vista no Adaptive Skin Weathering, codigo e arte nossos).
// Tres partes: cabeca, tronco+bracos, pernas. Cada uma de 0 a 1 de neve:
//  - andar na neve suja as pernas (neve funda / neve em po tambem o tronco);
//  - neve caindo em cima (ao ar livre) suja cabeca e ombros; levar bola de neve suja onde bateu;
//  - sai perto de fogo/lareira/fornalha/fogueira acesos, na agua (banho), devagar na chuva e em lugar quente;
//    pegar fogo ou lava tira tudo.
// O cliente so recebe o "estagio" (0 a 4) de cada parte, e so quando muda.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class SnowCoat {
    public static final int HEAD = 0, UPPER = 1, LEGS = 2;

    public float[] v = new float[3];
    public float wet;     // (16/12) roupa molhada 0..1 (neve derretendo no corpo, agua, chuva)
    public float hands;   // (16/12) dedos frios 0..1 (nao salvo)
    float chill;          // alvo de "congelando" (ticks de gelo do jogo) para a roupa molhada no frio
    Vec3 last;
    int sent = -1;

    public SnowCoat() {}
    SnowCoat(float h, float u, float l, float w) { v[0] = h; v[1] = u; v[2] = l; wet = w; }

    static final Codec<SnowCoat> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("head", 0f).forGetter(c -> c.v[HEAD]),
            Codec.FLOAT.optionalFieldOf("upper", 0f).forGetter(c -> c.v[UPPER]),
            Codec.FLOAT.optionalFieldOf("legs", 0f).forGetter(c -> c.v[LEGS]),
            Codec.FLOAT.optionalFieldOf("wet", 0f).forGetter(c -> c.wet)
    ).apply(i, SnowCoat::new));

    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BinosChristmas.MOD_ID);
    public static final Supplier<AttachmentType<SnowCoat>> COAT = ATTACHMENTS.register("snow_coat",
            () -> AttachmentType.builder(SnowCoat::new).serialize(CODEC).build());
    public static void register(IEventBus bus) { ATTACHMENTS.register(bus); }

    // 0 = limpo; 1..4 = cada vez mais neve
    static int stage(float x) { return x < 0.06f ? 0 : Math.min(4, 1 + (int) (x * 4)); }
    int packed() { return stage(v[HEAD]) | stage(v[UPPER]) << 3 | stage(v[LEGS]) << 6; }

    void add(int part, float by) { v[part] = Math.max(0, Math.min(1, v[part] + by)); }
    void all(float by) { for (int i = 0; i < 3; i++) add(i, by); }

    /** (16/12) neve caindo em cima (arvore, telhado, avalanche): cabeca e ombros, um pouco nas pernas */
    public static void dump(LivingEntity e, float amount) {
        if (e.level().isClientSide() || immune(e)) return;
        SnowCoat c = e.getData(COAT);
        c.add(HEAD, amount); c.add(UPPER, amount * 0.6f); c.add(LEGS, amount * 0.2f);
        sync(e, c, false);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        if (p.tickCount % 20 == 0) update(p, p.getData(COAT));
        else if (p.hasData(COAT)) ColdBody.everyTick(p, p.getData(COAT));
    }

    // (16/12) mobs tambem: cada um uma vez por segundo, espalhados pelos ticks. So cria os dados quando suja.
    @SubscribeEvent
    public static void onMobTick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof LivingEntity le) || le instanceof Player || le.level().isClientSide()
                || (le.tickCount + le.getId()) % 20 != 0 || !le.isAlive() || immune(le)) return;
        if (le.hasData(COAT)) { update(le, le.getData(COAT)); return; }
        if (gaining(le)) update(le, le.getData(COAT));
    }

    // golem de neve (e feito de neve) e allay (pet do Bino) nao sujam
    static boolean immune(LivingEntity e) {
        return e instanceof net.minecraft.world.entity.animal.SnowGolem || e instanceof net.minecraft.world.entity.animal.allay.Allay;
    }

    // sem dados ainda: so vale a pena criar se esta pegando neve agora
    static boolean gaining(LivingEntity le) {
        BlockPos pos = le.blockPosition();
        Level lvl = le.level();
        if (le.isInPowderSnow || le.wasInPowderSnow) return true;
        if (lvl.getBlockState(pos).is(Blocks.SNOW) || lvl.getBlockState(pos.below()).is(BlockTags.SNOW)) return true;
        return lvl.isRaining() && lvl.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.SNOW
                && lvl.canSeeSky(BlockPos.containing(le.getEyePosition()));
    }

    static void update(LivingEntity p, SnowCoat c) {
        Level lvl = p.level();
        BlockPos pos = p.blockPosition();
        Vec3 at = p.position();
        boolean moved = c.last != null && c.last.distanceToSqr(at) > 0.25;
        c.last = at;

        // ---- sujando
        BlockState feet = lvl.getBlockState(pos), under = lvl.getBlockState(pos.below());
        int layers = feet.is(Blocks.SNOW) ? feet.getValue(BlockStateProperties.LAYERS) : 0;
        boolean onSnow = layers > 0 || under.is(BlockTags.SNOW);
        if (p.isInPowderSnow || p.wasInPowderSnow) c.all(0.07f);
        else if (onSnow && moved && p.onGround()) {
            c.add(LEGS, p.isSprinting() ? 0.05f : 0.035f);
            if (layers >= 4) c.add(UPPER, 0.012f);   // neve funda chega na cintura
        }
        if (p.isCrouching() && onSnow) c.add(LEGS, 0.02f);   // ajoelhado na neve
        boolean sky = lvl.canSeeSky(BlockPos.containing(p.getEyePosition()));
        boolean snowing = lvl.isRaining() && sky && lvl.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.SNOW;
        if (snowing) { c.add(HEAD, 0.03f); c.add(UPPER, 0.018f); c.add(LEGS, 0.006f); }

        // ---- limpando
        float before = c.v[HEAD] + c.v[UPPER] + c.v[LEGS];
        if (p.isOnFire() || p.isInLava()) c.all(-1f);
        else if (p.isInWaterOrBubble()) c.all(p.isUnderWater() ? -0.5f : -0.25f);
        else {
            int heat = heat(lvl, pos);
            if (heat > 0) c.all(-0.035f * heat);   // ~10-30 s perto do fogo
            boolean rain = lvl.isRaining() && sky && !snowing && lvl.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN;
            if (rain) c.all(-0.03f);
            if (!snowing && !lvl.getBiome(pos).value().coldEnoughToSnow(pos)) c.all(-0.008f);   // lugar quente: derrete sozinho (~2 min)
        }
        float melted = Math.max(0, before - (c.v[HEAD] + c.v[UPPER] + c.v[LEGS]));
        if (p instanceof net.minecraft.server.level.ServerPlayer sp) ColdBody.update(sp, c, melted, snowing, sky);
        sync(p, c, false);
        // mob limpo de novo: some com os dados (nao fica salvo em todo bicho do mundo)
        // (16/12) so apaga quando esta limpo de verdade (antes apagava com neve ainda invisivel e o bicho nunca juntava)
        if (!(p instanceof Player) && c.v[HEAD] + c.v[UPPER] + c.v[LEGS] <= 0) p.removeData(COAT);
    }

    // fogo perto: fogo, lava, magma, fogueira, fornalhas e lareira acesas (3 blocos). Mais forte quanto mais perto.
    public static int heat(Level lvl, BlockPos c) {
        int best = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-3, -1, -3), c.offset(3, 2, 3))) {
            BlockState s = lvl.getBlockState(p);
            boolean hot = s.is(BlockTags.FIRE) || s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK)
                    || (s.is(BlockTags.CAMPFIRES) || s.getBlock() instanceof AbstractFurnaceBlock
                        || s.getBlock() instanceof com.bino.binoschristmas.chimney.FireplaceBlock)
                       && s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT);
            if (!hot) continue;
            int d = Math.max(Math.abs(p.getX() - c.getX()), Math.abs(p.getZ() - c.getZ()));
            best = Math.max(best, d <= 1 ? 3 : d == 2 ? 2 : 1);
            if (best == 3) break;
        }
        return best;
    }

    // bola de neve no jogador: neve onde bateu (cabeca ou corpo)
    @SubscribeEvent
    public static void onSnowball(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof Snowball) || !(e.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity p) || p.level().isClientSide()
                || immune(p)) return;
        SnowCoat c = p.getData(COAT);
        double y = hit.getLocation().y - p.getY();
        if (y > p.getEyeHeight() - 0.3) c.add(HEAD, 0.25f);
        else if (y > p.getBbHeight() * 0.4) c.add(UPPER, 0.15f);
        else c.add(LEGS, 0.15f);
        sync(p, c, false);
    }

    static void sync(LivingEntity p, SnowCoat c, boolean force) {
        int now = c.packed();
        if (!force && now == c.sent) return;
        c.sent = now;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Sync(p.getId(), now));
    }

    @SubscribeEvent
    public static void onTrack(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof LivingEntity p && e.getEntity() instanceof ServerPlayer viewer && p.hasData(COAT))
            PacketDistributor.sendToPlayer(viewer, new Sync(p.getId(), p.getData(COAT).packed()));
    }
    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) { if (e.getEntity() instanceof ServerPlayer p) sync(p, p.getData(COAT), true); }
    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) { if (e.getEntity() instanceof ServerPlayer p) sync(p, p.getData(COAT), true); }
    @SubscribeEvent public static void onDim(PlayerEvent.PlayerChangedDimensionEvent e) { if (e.getEntity() instanceof ServerPlayer p) sync(p, p.getData(COAT), true); }

    public record Sync(int id, int stages) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(BinosChristmas.id("snow_coat"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::id, ByteBufCodecs.VAR_INT, Sync::stages, Sync::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
