package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.lang.reflect.Method;

// Estado do inverno no cliente: vento, quanto esta nevando, frio do ar e frio do corpo.
//   ar frio (0..1): o lugar e frio? (bioma que neva, noite, altura). Decide respiracao e gelo no vidro
//   corpo frio (0..1): o jogador esta sentindo frio? Sobe devagar no frio ao ar livre, cai perto de fogo, abrigado
//     ou com roupa de couro. Com o Bino's Vanilla+, usa a exposicao ao frio dele (a mesma do termometro)
//   neve (0..1) e nevasca (0..1): chuva/trovoada num lugar frio
// Os outros efeitos (particulas, som, neblina, tela, pegadas, vidro) leem daqui.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class WinterClient {
    private WinterClient() {}

    static float snow, blizzard, airCold, bodyCold, exposed, frost;
    static Vec3 wind = Vec3.ZERO;
    static float windStrength;
    static float gustNow;   // (16/12) rajada de agora 0..1 (nevasca forte)
    private static float heatNear;
    // blocos que esquentam quando acesos (ex.: a lareira do Christmas+): tag <mod>:heat_sources
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> HEAT_SOURCES =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, Winter.id("heat_sources"));
    private static int teethTimer;
    private static WindSound windSound;

    public static float snow() { return snow; }
    public static float blizzard() { return blizzard; }
    public static float bodyCold() { return bodyCold; }
    public static float frost() { return frost; }
    public static Vec3 wind() { return wind; }

    // frio do ar num ponto (0..1)
    public static float airColdAt(Level level, BlockPos p) {
        Holder<Biome> b = level.getBiome(p);
        float t = b.value().getBaseTemperature();
        float c = b.value().coldEnoughToSnow(p) ? 0.75f : Mth.clamp((0.45f - t) * 1.6f, 0f, 0.6f);
        if (level.isNight()) c += 0.15f;
        if (p.getY() > 110) c += Math.min(0.2f, (p.getY() - 110) / 200f);
        return Mth.clamp(c, 0f, 1f);
    }

    // o jogador esta tremendo? (0..1)
    public static float shiver(Player p) {
        if (p == Minecraft.getInstance().player) return Mth.clamp((bodyCold - 0.55f) / 0.45f, 0f, 1f);
        return airColdAt(p.level(), p.blockPosition()) > 0.85f && p.level().isRaining() ? 0.4f : 0f;   // outros: estimativa
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!WinterGate.active() || p == null || mc.level == null || mc.isPaused()) return;
        Level level = mc.level;
        BlockPos pos = p.blockPosition();
        float t = level.getGameTime();

        // vento: direcao gira devagar, rajadas mais fortes com tempestade
        float rain = level.getRainLevel(1f), thunder = level.getThunderLevel(1f);
        float ang = (float) (Math.sin(t * 0.00031) * 2.4 + Math.sin(t * 0.00007) * 1.7);
        float gust = 0.5f + 0.5f * (float) (Math.sin(t * 0.021) * Math.sin(t * 0.0137 + 1.3));
        windStrength = 0.12f + 0.3f * rain + 0.6f * thunder + gust * (0.08f + 0.35f * thunder);
        wind = new Vec3(Mth.cos(ang), 0, Mth.sin(ang)).scale(windStrength * 0.22);
        gustNow = Mth.clamp((gust - 0.55f) / 0.45f, 0f, 1f);

        airCold = airColdAt(level, pos);
        boolean coldBiome = level.getBiome(pos).value().coldEnoughToSnow(pos);
        snow = coldBiome ? rain : 0f;
        blizzard = coldBiome ? thunder : 0f;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        exposed = Mth.lerp(0.1f, exposed, p.getEyeY() >= top - 0.5 ? 1f : 0.15f);

        // fontes de calor por perto (a cada 2 s)
        if (p.tickCount % 40 == 0) heatNear = heat(level, pos);
        bodyCold = Mth.clamp(bodyCold + bodyRate(p), 0f, 1f);
        Float vanilla = vanillaPlusCold();
        if (vanilla != null) bodyCold = vanilla;

        // gelo no vidro: junta devagar no frio (mais com neve), derrete devagar no calor
        float frostTarget = airCold > 0.6f ? Math.min(1f, (airCold - 0.6f) * 2.5f + snow * 0.4f + blizzard * 0.3f) : 0f;
        frost += (frostTarget - frost) * (frostTarget > frost ? 0.0012f : 0.003f);

        // dentes batendo quando treme forte
        float sh = shiver(p);
        if (sh > 0.5f && --teethTimer <= 0) {
            teethTimer = 20 + p.getRandom().nextInt(30);
            for (int i = 0; i < 3; i++) level.playLocalSound(p.getX(), p.getEyeY(), p.getZ(), Winter.TEETH.get(), SoundSource.PLAYERS, 0.12f * sh, 1.8f + i * 0.05f, false);
        }

        // som do vento forte
        float vol = windVolume();
        if (vol > 0.02f && (windSound == null || windSound.isStopped())) {
            windSound = new WindSound();
            mc.getSoundManager().play(windSound);
        }
        WinterFx.tick(mc, p);
        Blizzard.tick(mc, p);
    }

    static float windVolume() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0f;
        float k = Mth.clamp((windStrength - 0.35f) / 0.6f, 0f, 1f);
        return k * exposed * (0.4f + 0.6f * Math.max(snow, blizzard));
    }

    static float windPitch() { return 0.5f + windStrength * 0.25f; }

    private static float bodyRate(Player p) {
        float warm = heatNear;
        // roupa: couro e couro com forro (de qualquer mod) ajudam
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (p.getItemBySlot(s).getItem() instanceof ArmorItem a && a.getMaterial().equals(ArmorMaterials.LEATHER)) warm += 0.12f;
        if (p.isInWater() && airCold > 0.5f) warm -= 0.6f;
        float cold = airCold * (0.4f + 0.6f * exposed) + snow * 0.15f + blizzard * 0.25f - warm;
        return cold > 0.6f ? (cold - 0.6f) * 0.004f : -0.006f;   // ~1 min para ficar com muito frio
    }

    private static float heat(Level level, BlockPos c) {
        float h = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-4, -2, -4), c.offset(4, 2, 4))) {
            BlockState s = level.getBlockState(q);
            if (s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT)) h = Math.max(h, 1f);
            else if (s.is(HEAT_SOURCES) && (!s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                    || s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT))) h = Math.max(h, 1f);   // lareira do Christmas+ (tag)
            else if (s.is(Blocks.LAVA) || s.is(BlockTags.FIRE)) h = Math.max(h, 0.8f);
            else if (s.is(Blocks.MAGMA_BLOCK)) h = Math.max(h, 0.3f);
            else if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN)) h = Math.max(h, 0.15f);
        }
        return h;
    }

    // Bino's Vanilla+ instalado: a exposicao ao frio dele vira o "corpo frio" (0 = nada, 1 = etapa 3)
    private static Method vpHas, vpExposure;
    private static boolean vpTried;
    private static Float vanillaPlusCold() {
        try {
            if (!vpTried) {
                vpTried = true;
                Class<?> c = Class.forName("com.bino.binosvanillaplus.client.thirst.ClientTemperature");
                vpHas = c.getMethod("has");
                vpExposure = c.getMethod("exposure");
            }
            if (vpHas == null || !(Boolean) vpHas.invoke(null)) return null;
            int ex = (Integer) vpExposure.invoke(null);
            return Mth.clamp(-ex / 90f, 0f, 1f);
        } catch (Throwable t) {
            vpHas = null;
            return null;
        }
    }

    public static boolean vanillaPlus() { return vpHas != null; }

    // boca de uma entidade (respiracao)
    static Vec3 mouth(LivingEntity e, float pt) {
        float yaw = Mth.rotLerp(pt, e.yHeadRotO, e.yHeadRot) * Mth.DEG_TO_RAD;
        float pitch = e.getViewXRot(pt) * Mth.DEG_TO_RAD;
        Vec3 eye = e.getEyePosition(pt);
        return eye.add(-Mth.sin(yaw) * 0.3, -0.12 - Mth.sin(pitch) * 0.2, Mth.cos(yaw) * 0.3);
    }
}
