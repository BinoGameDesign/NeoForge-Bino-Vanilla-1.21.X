package com.bino.binoscombat.client.combat;

import com.bino.binoscombat.combat.CombatMove;
import com.bino.binoscombat.combat.MoveTiming;
import com.bino.binosmovement.client.face.Face;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// Rosto vivo (Movement) ligado aos golpes do Combat (30/11). Muda os alvos do rosto conforme o golpe e o momento dele
// (antes do acerto, no acerto, depois), usando os marcadores de acerto das animacoes do Blockbench:
//  - leves/aereos/avancos: testa franzida; no instante de cada acerto solta um "ha!" (boca entreaberta);
//  - pesados e finalizadores (Julgamento, Quebra-Guarda, Tempestade, Tormenta, Surpresa, Meteoro, Lancador...):
//    na preparacao dentes cerrados e olhos apertados; do acerto em diante, grito (boca bem aberta, olhos arregalados);
//  - carregando o pesado: aperta os olhos e fecha a boca cada vez mais forte;
//  - Parry: olhos arregalados e sobrancelhas no alto (o instante do reflexo), depois firme;
//  - Issen: olhos fechados (calma) ate o corte, depois abre com a testa franzida;
//  - Rajada: grita a cada golpe; Critico e Facada pelas costas: olhar frio (meio fechado), boca fechada;
//  - rolamento: olhos apertados; guarda quebrada (atordoado): boca aberta, sobrancelhas de dor, olhos meio fechados;
//  - em todo golpe: uma piscada rapida no instante de cada impacto (marcador de acerto).
// Vale para o proprio jogador e para os outros jogadores (os golpes deles chegam pelo servidor).
public final class FaceCombat {
    private FaceCombat() {}

    private static final java.util.Map<Integer, float[]> LAST = new java.util.HashMap<>();   // golpe e progresso da ultima vez

    static void apply(LivingEntity e, float age, float[] t) {
        Minecraft mc = Minecraft.getInstance();
        boolean me = e == mc.player;
        long now = System.currentTimeMillis();
        if (me && Defense.stunned()) { t[Face.OPEN] = 0.5f; t[Face.MOUTH] = 0.8f; t[Face.BROW_Y] = -0.8f; t[Face.TILT] = -1f; return; }
        if (e instanceof Player p && DodgeRoll.rolling(p)) { t[Face.OPEN] = 0.3f; t[Face.MOUTH] = 0f; t[Face.TILT] = 0.6f; return; }
        if (me && CombatMoves.charging()) {
            float k = CombatMoves.chargeProgress(now);
            t[Face.OPEN] = 0.75f - 0.4f * k; t[Face.MOUTH] = 0f; t[Face.TILT] = 0.6f + 0.4f * k; t[Face.BROW_Y] = 0.4f;
            return;
        }
        float[] a = CombatMoves.activeFor(e.getId());
        if (a == null) return;
        CombatMove m = CombatMove.of((int) a[0]);
        float u = a[1];
        float[] hits = MoveTiming.hitFractions(m, a[2] > 0.5f);
        float first = hits.length > 0 ? hits[0] : 0.4f;
        boolean nearHit = false;
        for (float h : hits) if (u >= h - 0.06f && u <= h + 0.14f) nearHit = true;
        // (30/11) piscada no instante do impacto: quando o golpe passa por um marcador de acerto
        float[] prev = LAST.get(e.getId());
        if (prev != null && (int) prev[0] == m.ordinal() && prev[1] < u) {
            for (float h : hits) if (prev[1] < h && u >= h) { Face.blinkNow(e); break; }
        }
        LAST.put(e.getId(), new float[]{m.ordinal(), u});
        if (LAST.size() > 256) LAST.clear();
        int tick = (int) age;
        switch (m) {
            case HEAVY, JUDGMENT, GUARD_BREAK, TEMPEST, TORMENTA, SURPRISE, METEOR, LAUNCHER, PIERCE, ROLL_THRUST, DANCE -> {
                if (u < first - 0.04f) { t[Face.OPEN] = 0.45f; t[Face.MOUTH] = 0f; t[Face.TILT] = 1f; t[Face.BROW_Y] = 0.4f; }
                else { t[Face.OPEN] = 1f; t[Face.MOUTH] = u < first + 0.45f ? 1f : 0.4f; t[Face.TILT] = 1f; t[Face.BROW_Y] = 0.2f; }
            }
            case PARRY -> {
                if (u < 0.4f) { t[Face.OPEN] = 1f; t[Face.BROW_Y] = -0.9f; t[Face.TILT] = 0f; t[Face.MOUTH] = 0.25f; }
                else { t[Face.OPEN] = 0.8f; t[Face.BROW_Y] = 0.2f; t[Face.TILT] = 0.7f; t[Face.MOUTH] = 0f; }
            }
            case ISSEN -> {
                if (u < first) { t[Face.OPEN] = 0f; t[Face.MOUTH] = 0f; t[Face.TILT] = 0f; t[Face.BROW_Y] = 0f; }
                else { t[Face.OPEN] = 0.9f; t[Face.TILT] = 0.9f; t[Face.BROW_Y] = 0.3f; t[Face.MOUTH] = 0f; }
            }
            case RUSH -> { t[Face.TILT] = 1f; t[Face.BROW_Y] = 0.3f; t[Face.MOUTH] = (tick / 2) % 2 == 0 ? 1f : 0.4f; t[Face.OPEN] = 0.9f; }
            case CRITICAL, BACKSTAB -> { t[Face.OPEN] = 0.5f; t[Face.TILT] = 0.8f; t[Face.BROW_Y] = 0.3f; t[Face.MOUTH] = nearHit ? 0.3f : 0f; }
            case DASH -> { t[Face.OPEN] = 0.6f; t[Face.TILT] = 0.5f; t[Face.MOUTH] = 0f; }
            default -> {   // leves, aereos, avanco, pulo, rolando com golpe, quebras
                t[Face.TILT] = 1f; t[Face.BROW_Y] = 0.3f;
                t[Face.MOUTH] = nearHit ? 0.6f : 0f;
                t[Face.OPEN] = nearHit ? 1f : 0.8f;
            }
        }
    }
}
