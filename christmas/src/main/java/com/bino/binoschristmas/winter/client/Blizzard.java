package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// Nevasca forte (16/12, pedido do Bino): quando neva com trovoada num lugar frio, ao ar livre.
//  - vento empurra (mais nas rajadas; agachado empurra pouco); andar contra o vento fica pesado;
//  - rajadas: a neve vem de lado, a neblina fecha ainda mais (ate ~7 blocos) e fica bem branca por uns segundos;
//  - redemoinhos de neve levantando do chao (neve coberta) e "fitas" de neve correndo rente ao chao.
// So no cliente (o movimento do jogador e do proprio cliente); a neblina/flocos de antes continuam no WinterFx.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class Blizzard {
    private Blizzard() {}

    /** forca da nevasca onde o jogador esta (0 = nada, 1 = rajada forte ao ar livre) */
    static float power() { return WinterClient.blizzard * WinterClient.exposed; }

    static void tick(Minecraft mc, LocalPlayer p) {
        float pw = power();
        if (pw < 0.05f) return;
        Level level = mc.level;
        RandomSource r = p.getRandom();
        Vec3 w = WinterClient.wind;
        float gust = WinterClient.gustNow;
        // empurrao do vento (rajada forte: ~1 bloco/s de arrasto no chao)
        if (!p.getAbilities().flying && !p.isPassenger() && !p.isInWater()) {
            double k = pw * (0.025 + 0.075 * gust) * (p.isCrouching() ? 0.3 : 1.0) * (p.onGround() ? 1.0 : 1.4);
            p.setDeltaMovement(p.getDeltaMovement().add(w.x * k, 0, w.z * k));
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        // neve de lado nas rajadas
        int n = (int) (pw * (20 + 70 * gust));
        for (int i = 0; i < n; i++) {
            double x = cam.x + (r.nextDouble() - 0.5) * 24 - w.x * 40, z = cam.z + (r.nextDouble() - 0.5) * 24 - w.z * 40;
            double y = cam.y + (r.nextDouble() - 0.3) * 8;
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) > y) continue;
            level.addParticle(Winter.SNOWFLAKE.get(), x, y, z, w.x * (3 + 3 * gust), -0.01 - r.nextDouble() * 0.02, w.z * (3 + 3 * gust));
        }
        // fitas de neve correndo rente ao chao
        for (int i = 0; i < (int) (pw * 10 * (0.4 + gust)); i++) {
            double x = cam.x + (r.nextDouble() - 0.5) * 18, z = cam.z + (r.nextDouble() - 0.5) * 18;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
            if (!snowy(level, new BlockPos(Mth.floor(x), top, Mth.floor(z)))) continue;
            level.addParticle(Winter.SNOWFLAKE.get(), x, top + 0.02 + r.nextDouble() * 0.25, z, w.x * 4, 0.0, w.z * 4);
        }
        // redemoinho de neve: de vez em quando, perto, sobe girando
        if (r.nextFloat() < pw * 0.03f * (0.5f + gust)) {
            double cx = p.getX() + (r.nextDouble() - 0.5) * 16, cz = p.getZ() + (r.nextDouble() - 0.5) * 16;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(cx), Mth.floor(cz));
            if (snowy(level, new BlockPos(Mth.floor(cx), top, Mth.floor(cz))))
                for (int i = 0; i < 40; i++) {
                    double a = i * 0.55, rad = 0.25 + i * 0.03, y = top + i * 0.06;
                    level.addParticle(Winter.SNOWFLAKE.get(), cx + Math.cos(a) * rad, y, cz + Math.sin(a) * rad,
                            -Math.sin(a) * 0.12 + w.x, 0.05 + r.nextDouble() * 0.03, Math.cos(a) * 0.12 + w.z);
                }
        }
        if (gust > 0.6f && r.nextFloat() < 0.05f)   // fiapo de nuvem branca passando
            level.addParticle(ParticleTypes.CLOUD, cam.x - w.x * 30 + (r.nextDouble() - 0.5) * 10, cam.y + r.nextDouble() * 3, cam.z - w.z * 30 + (r.nextDouble() - 0.5) * 10, w.x * 5, 0, w.z * 5);
    }

    static boolean snowy(Level level, BlockPos top) {
        return level.getBlockState(top).is(net.minecraft.world.level.block.Blocks.SNOW) || level.getBlockState(top.below()).is(net.minecraft.tags.BlockTags.SNOW);
    }

    // rajada: neblina fecha ainda mais e fica branca (depois da neblina normal da nevasca no WinterFx)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFog(ViewportEvent.RenderFog e) {
        if (!WinterGate.active() || e.getType() != FogType.NONE) return;
        float k = power() * WinterClient.gustNow;
        if (k < 0.02f) return;
        float far = Mth.lerp(k, e.getFarPlaneDistance(), 7f);
        e.setFarPlaneDistance(Math.min(e.getFarPlaneDistance(), far));
        e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(), far * 0.02f));
        e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!WinterGate.active()) return;
        float k = power() * WinterClient.gustNow * 0.7f;
        if (k < 0.02f) return;
        e.setRed(Mth.lerp(k, e.getRed(), 0.88f));
        e.setGreen(Mth.lerp(k, e.getGreen(), 0.91f));
        e.setBlue(Mth.lerp(k, e.getBlue(), 0.95f));
    }
}
