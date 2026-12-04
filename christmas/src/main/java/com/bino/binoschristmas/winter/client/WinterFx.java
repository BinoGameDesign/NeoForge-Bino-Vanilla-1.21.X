package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.util.HashMap;
import java.util.Map;

// Efeitos do inverno no mundo: flocos de neve com vento (mais e mais rapidos na nevasca), neve soprada do chao,
// respiracao no frio (jogadores e aldeoes), neblina branca na nevasca, tremedeira (camera e corpo).
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class WinterFx {
    private WinterFx() {}

    private static final Map<Integer, Integer> BREATH = new HashMap<>();   // entidade -> ticks ate a proxima baforada

    static void tick(Minecraft mc, LocalPlayer p) {
        Level level = mc.level;
        RandomSource r = p.getRandom();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        // flocos: em volta da camera, so onde o ceu esta aberto e o lugar e frio
        float amount = WinterClient.snow * 22 + WinterClient.blizzard * 90;
        int n = (int) amount + (r.nextFloat() < amount - (int) amount ? 1 : 0);
        Vec3 w = WinterClient.wind;
        for (int i = 0; i < n; i++) {
            double x = cam.x + (r.nextDouble() - 0.5) * 32 - w.x * 30, z = cam.z + (r.nextDouble() - 0.5) * 32 - w.z * 30;
            double y = cam.y + r.nextDouble() * 14 - 2;
            BlockPos bp = BlockPos.containing(x, y, z);
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, bp.getX(), bp.getZ()) > y) continue;
            if (!level.getBiome(bp).value().coldEnoughToSnow(bp)) continue;
            level.addParticle(Winter.SNOWFLAKE.get(), x, y, z, w.x, -0.04 - r.nextDouble() * 0.04, w.z);
        }
        // neve soprada do chao com vento forte (mesmo sem nevar), num lugar coberto de neve
        if (WinterClient.windStrength > 0.45f && WinterClient.airCold > 0.6f) {
            for (int i = 0; i < (int) (WinterClient.windStrength * 6); i++) {
                double x = cam.x + (r.nextDouble() - 0.5) * 20, z = cam.z + (r.nextDouble() - 0.5) * 20;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
                BlockPos bp = new BlockPos(Mth.floor(x), top, Mth.floor(z));
                if (!level.getBlockState(bp).is(net.minecraft.world.level.block.Blocks.SNOW) && !level.getBlockState(bp.below()).is(net.minecraft.tags.BlockTags.SNOW)) continue;
                level.addParticle(Winter.SNOWFLAKE.get(), x, top + 0.05 + r.nextDouble() * 0.4, z, w.x * 2.2, 0.01, w.z * 2.2);
            }
        }
        // respiracao: jogadores e aldeoes num lugar frio
        if (p.tickCount % 2 == 0) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24),
                    x -> x instanceof Player || x instanceof AbstractVillager)) {
                if (e.isInWater() || e.isInvisible() || e == p && mc.options.getCameraType().isFirstPerson() && r.nextFloat() < 0.5f) continue;
                if (WinterClient.airColdAt(level, e.blockPosition()) < 0.6f) continue;
                int left = BREATH.merge(e.getId(), -2, Integer::sum);   // este tick roda a cada 2 ticks
                if (left > 0) continue;
                // (04/12) igual a respiracao das renas: 3 a 5 nuvenzinhas do jogo saindo devagar para a frente
                boolean fast = e.isSprinting() || e.getDeltaMovement().horizontalDistanceSqr() > 0.02;
                BREATH.put(e.getId(), fast ? 12 + r.nextInt(8) : 45 + r.nextInt(50));
                Vec3 m = WinterClient.mouth(e, 1f);
                float yaw = e.yHeadRot * Mth.DEG_TO_RAD;
                for (int i = 0; i < 3 + r.nextInt(3); i++)
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, m.x, m.y, m.z, -Mth.sin(yaw) * 0.03 + (r.nextDouble() - 0.5) * 0.01,
                            0.004, Mth.cos(yaw) * 0.03 + (r.nextDouble() - 0.5) * 0.01);
            }
            if (BREATH.size() > 64) BREATH.clear();
        }
    }

    // nevasca: neblina branca e perto
    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog e) {
        if (!WinterGate.active() || e.getType() != FogType.NONE) return;
        float k = Math.max(WinterClient.blizzard * 0.95f, WinterClient.snow * 0.25f) * WinterClient.exposed;
        if (k < 0.02f) return;
        float far = Mth.lerp(k, e.getFarPlaneDistance(), 18f);
        e.setFarPlaneDistance(Math.min(e.getFarPlaneDistance(), far));
        e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(), far * 0.05f));
        e.setCanceled(true);   // a NeoForge so aplica a neblina mudada com o evento cancelado
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!WinterGate.active()) return;
        float k = WinterClient.blizzard * 0.8f * WinterClient.exposed;
        if (k < 0.02f) return;
        e.setRed(Mth.lerp(k, e.getRed(), 0.80f));
        e.setGreen(Mth.lerp(k, e.getGreen(), 0.84f));
        e.setBlue(Mth.lerp(k, e.getBlue(), 0.90f));
    }

    // tremedeira na camera (o Vanilla+ ja treme a camera com o termometro dele: ai nao repete)
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (!WinterGate.active() || mc.player == null || WinterClient.vanillaPlus()) return;
        float s = WinterClient.shiver(mc.player);
        if (s <= 0) return;
        float t = (mc.player.tickCount + (float) e.getPartialTick()) * 2.1f;
        e.setRoll(e.getRoll() + Mth.sin(t) * 0.45f * s);
        e.setYaw(e.getYaw() + Mth.sin(t * 1.37f + 1f) * 0.25f * s);
    }

    // tremedeira no corpo: o modelo inteiro treme um pouquinho (todo mundo ve)
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(RenderLivingEvent.Pre<?, ?> e) {
        if (!WinterGate.active() || !(e.getEntity() instanceof Player p)) return;
        float s = WinterClient.shiver(p);
        if (s <= 0) return;
        float t = (p.tickCount + e.getPartialTick()) * 3.1f + p.getId();
        PoseStack ps = e.getPoseStack();
        ps.translate(Mth.sin(t) * 0.012f * s, 0, Mth.cos(t * 1.3f) * 0.012f * s);
    }
}
