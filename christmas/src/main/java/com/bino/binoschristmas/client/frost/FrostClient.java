package com.bino.binoschristmas.client.frost;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.winter.WinterGate;
import com.bino.binoschristmas.winter.client.WinterClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// (14/12) Quanto as plantas congelaram (0 a 3). Nevando em bioma frio vai subindo (nevasca: ~1 nivel por minuto;
// neve: ~1 a cada 2,5 min); sem neve volta a descer (~1 a cada 2 min). Quando muda de nivel, redesenha o terreno em volta.
// Vale para as plantas ao ar livre (luz do ceu) em biomas onde neva.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class FrostClient {
    private FrostClient() {}

    private static float amount;   // 0..3
    private static volatile int level;

    public static int levelAt(BlockAndTintGetter region, BlockPos pos) {
        int lv = level;
        if (lv == 0) return 0;
        var mc = Minecraft.getInstance();
        if (mc.level == null || region.getBrightness(LightLayer.SKY, pos) < 10) return 0;
        if (!mc.level.getBiome(pos).value().coldEnoughToSnow(pos)) return 0;
        return lv;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { amount = 0; level = 0; return; }
        if (mc.isPaused()) return;
        float snow = WinterGate.active() ? WinterClient.snow() : 0f, blizzard = WinterGate.active() ? WinterClient.blizzard() : 0f;
        if (blizzard > 0.3f) amount += 1f / 1200f;
        else if (snow > 0.5f) amount += 1f / 3000f;
        else amount -= 1f / 2400f;
        amount = Math.max(0f, Math.min(FrostSprites.LEVELS, amount));
        int lv = (int) Math.floor(amount + (amount > level ? 0f : 0.999f));   // folga: nao fica trocando na beira
        lv = Math.max(0, Math.min(FrostSprites.LEVELS, lv));
        if (lv != level) {
            level = lv;
            redraw(mc);
        }
    }

    private static void redraw(Minecraft mc) {
        int r = mc.options.getEffectiveRenderDistance();
        SectionPos c = SectionPos.of(mc.player.blockPosition());
        int minY = mc.level.getMinSection(), maxY = mc.level.getMaxSection();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = minY; y < maxY; y++)
            mc.levelRenderer.setSectionDirty(c.x() + x, y, c.z() + z);
    }
}
