package com.bino.binoscombat.client.combat;

import com.bino.binoscombat.BinosCombat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Estamina UNICA (30/11, HUD novo do Bino): o que era a de combate e a de movimento virou um so circulo.
//  - Maximo = 120 + 2 por ponto de Agilidade (a antiga de combate) + 100 (a antiga de movimento).
//  - Gastos iguais aos de antes: golpe leve 20, pesado 40, avanco 20, rolamento 20, bloqueio errado 40 (escudo 20),
//    segurar a defesa a toa 20; correr 6/s, nado rapido 10/s, subir escada/trepadeira 12/s.
//  - Volta 0,6 s depois do ultimo gasto: 60/s (15/s defendendo). Parry +40, levantar o inimigo +40, Issen enche tudo.
//  - Sai golpe com pelo menos 1 ponto. Zerada: nao corre ate voltar a 20% do maximo.
// O desenho (anel verde liso) fica no HUD do Vanilla+ (client/hud/BinoHud), que le fraction()/deniedAt().
@EventBusSubscriber(modid = BinosCombat.MOD_ID, value = Dist.CLIENT)
public final class Stamina {
    private Stamina() {}

    public static final float LIGHT = 20, HEAVY = 40, DASH = 20, ROLL = 20, BLOCK = 40, BLOCK_SHIELD = 20, BLOCK_WASTED = 20;
    public static final float BASE_COMBAT = 120, NORMAL_MAX = 100;
    private static final float REGEN = 60f, REGEN_BLOCKING = 15f;

    private static float value = BASE_COMBAT + NORMAL_MAX;
    private static long lastUse = -100000, deniedAt = -100000;
    private static boolean winded;   // zerou: sem correr ate voltar a 20%

    private static long now() { return System.currentTimeMillis(); }

    // rosto vivo (Movement): ofega cansado e franze a testa em guarda
    static {
        com.bino.binosmovement.client.face.Face.tiredFn = e -> e == Minecraft.getInstance().player && !free() && (winded || fraction() < 0.15f);
        com.bino.binosmovement.client.face.Face.guardFn = e -> e == Minecraft.getInstance().player && Defense.blocking();
        com.bino.binosmovement.client.face.Face.combatMod = FaceCombat::apply;   // reacoes aos golpes
        // golpe/carga desenhando as maos: o corpo da primeira pessoa nao poe os itens nos bracos dele (sem espada dupla)
        com.bino.binosmovement.client.FirstPersonBody.handsBusyFn = p -> CombatMoves.charging() || CombatMoves.activeFor(p.getId()) != null;
    }

    private static boolean free() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null || p.isCreative() || p.isSpectator();
    }

    /** maximo da estamina (unica): 120 + 2 por Agilidade + 100 */
    public static float combatMax() { return BASE_COMBAT + 2f * com.bino.binoscombat.CombatHooks.clientAgility() + NORMAL_MAX; }
    public static float max() { return combatMax(); }
    public static float combat() { return free() ? combatMax() : value; }
    /** 0..1 para o desenho */
    public static float fraction() { return Mth.clamp(combat() / combatMax(), 0f, 1f); }
    public static long deniedAt() { return deniedAt; }
    public static boolean winded() { return winded && !free(); }
    /** desenhar o anel? (criativo/espectador nao gastam) */
    public static boolean shown() { return !free(); }

    // gasta estamina; com pelo menos 1 ponto a acao sai (e a estamina fica em zero)
    public static boolean use(float cost) {
        if (free()) return true;
        if (value <= 0) { denied(); return false; }
        value = Math.max(0, value - cost);
        lastUse = now();
        return true;
    }

    // gasto sem condicao (bloqueio): true se zerou
    public static boolean drain(float cost) {
        if (free()) return false;
        value = Math.max(0, value - cost);
        lastUse = now();
        return value <= 0;
    }

    public static void give(float v) { value = Math.min(combatMax(), value + v); }
    public static void fill() { value = combatMax(); }
    public static void denied() { deniedAt = now(); }

    public static boolean canSprint() { return free() || !winded; }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) { value = BASE_COMBAT + NORMAL_MAX; winded = false; return; }
        long now = now();
        float max = combatMax();
        if (value > max) value = max;
        if (free()) { value = max; winded = false; return; }
        // movimento gasta do mesmo circulo
        float drain = 0;
        boolean moving = p.getDeltaMovement().horizontalDistanceSqr() > 1e-4;
        if (p.isSprinting() && moving && !p.isSwimming()) drain += 6f;
        if (p.isSwimming() && moving) drain += 10f;
        if (p.onClimbable() && p.getDeltaMovement().y > 0.05) drain += 12f;
        if (drain > 0) { value = Math.max(0, value - drain / 20f); lastUse = now; }
        else if (now - lastUse > 600 && value < max) value = Math.min(max, value + (Defense.blocking() ? REGEN_BLOCKING : REGEN) / 20f);
        if (value <= 0) winded = true;
        else if (winded && value >= max * 0.2f) winded = false;
        if (winded && p.isSprinting()) p.setSprinting(false);
    }
}
