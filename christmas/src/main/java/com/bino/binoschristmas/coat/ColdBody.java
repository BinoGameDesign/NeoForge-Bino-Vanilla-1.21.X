package com.bino.binoschristmas.coat;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

// Roupa molhada e dedos congelando (16/12, pedido do Bino). So jogadores. Roda junto com a neve no corpo (1x por s).
//
// ROUPA MOLHADA (0..1, salva): a neve que derrete no corpo vira agua na roupa; entrar na agua encharca; chuva molha.
//  Seca perto do fogo (rapido), em lugar quente (devagar), quase nada no frio. Molhado num lugar frio e longe do fogo:
//  o frio do jogo vai chegando (geada na tela e passos mais lentos, sem chegar a machucar). Pinga agua.
//
// DEDOS CONGELANDO (0..1): sobem no frio ao ar livre (mais nevando, na nevasca, de noite, com a roupa molhada);
//  peitoral de couro (casaco) corta pela metade; tocha/lanterna/fogueira na mao, perto do fogo ou dentro de casa
//  esquentam. Com os dedos frios minerar e atacar ficam mais lentos (ate -45% / -35%). Aviso na barra quando muda.
public final class ColdBody {
    private ColdBody() {}

    static final net.minecraft.resources.ResourceLocation MINE = BinosChristmas.id("cold_fingers_mine"), HIT = BinosChristmas.id("cold_fingers_attack");

    static void update(ServerPlayer p, SnowCoat c, float melted, boolean snowing, boolean sky) {
        Level lvl = p.level();
        BlockPos pos = p.blockPosition();
        int heat = SnowCoat.heat(lvl, pos);
        boolean cold = lvl.getBiome(pos).value().coldEnoughToSnow(pos) || com.bino.binoschristmas.winter.ColdSnap.active() && lvl.getBiome(pos).value().getBaseTemperature() <= 0.9f;
        boolean raining = lvl.isRaining() && sky && !snowing;

        // ---- roupa molhada
        c.wet += melted * 0.8f;
        if (p.isInWaterOrBubble()) c.wet = Math.max(c.wet, p.isUnderWater() ? 1f : 0.7f);
        if (raining) c.wet += 0.02f;
        if (heat > 0) c.wet -= 0.03f * heat;
        else if (!cold && !raining) c.wet -= 0.01f;
        else c.wet -= 0.002f;
        if (p.isOnFire()) c.wet -= 0.2f;
        c.wet = Math.max(0, Math.min(1, c.wet));
        c.chill = cold && heat == 0 && !p.isInWaterOrBubble() ? c.wet * 110f : 0f;   // ate 110 de 140 (nao machuca)
        if (c.chill >= 70f) com.bino.binoschristmas.missions.Missions.award(p, com.bino.binoschristmas.missions.Secrets.SOAKED);   // missao secreta: encharcado no frio
        if (c.wet > 0.2f && !p.isInWaterOrBubble())
            ((ServerLevel) lvl).sendParticles(ParticleTypes.FALLING_WATER, p.getX(), p.getY() + 0.9, p.getZ(), 1 + (int) (c.wet * 3), 0.25, 0.4, 0.25, 0);

        // ---- dedos congelando
        float before = c.hands;
        boolean warmHand = holdsFire(p);
        if (!cold || heat > 0 || warmHand || !sky && !p.isInWaterOrBubble()) {
            c.hands -= 0.03f + 0.05f * heat + (warmHand ? 0.04f : 0f);
        } else {
            float rate = 0.006f + (snowing ? 0.008f : 0f) + (lvl.isThundering() && snowing ? 0.012f : 0f) + (lvl.isNight() ? 0.004f : 0f) + c.wet * 0.012f;
            if (p.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE)) rate *= 0.5f;
            c.hands += rate;
        }
        c.hands = Math.max(0, Math.min(1, c.hands));
        apply(p, c.hands);
        if (before < 0.35f && c.hands >= 0.35f) p.displayClientMessage(Component.translatable("message.binoschristmas.fingers.numb"), true);
        else if (before < 0.7f && c.hands >= 0.7f) p.displayClientMessage(Component.translatable("message.binoschristmas.fingers.freezing"), true);
        else if (before >= 0.35f && c.hands < 0.2f) {
            p.displayClientMessage(Component.translatable("message.binoschristmas.fingers.warm"), true);
            com.bino.binoschristmas.missions.Missions.award(p, com.bino.binoschristmas.missions.Missions.WARM_HANDS);   // missao
        }
    }

    static boolean holdsFire(ServerPlayer p) {
        for (var st : new net.minecraft.world.item.ItemStack[]{p.getMainHandItem(), p.getOffhandItem()})
            if (st.is(Items.TORCH) || st.is(Items.SOUL_TORCH) || st.is(Items.LANTERN) || st.is(Items.SOUL_LANTERN) || st.is(Items.CAMPFIRE)) return true;
        return false;
    }

    static void apply(ServerPlayer p, float hands) {
        float k = hands < 0.2f ? 0 : (hands - 0.2f) / 0.8f;
        set(p.getAttribute(Attributes.BLOCK_BREAK_SPEED), MINE, -0.45 * k);
        set(p.getAttribute(Attributes.ATTACK_SPEED), HIT, -0.35 * k);
    }

    static void set(AttributeInstance a, net.minecraft.resources.ResourceLocation id, double v) {
        if (a == null) return;
        if (v == 0) { a.removeModifier(id); return; }
        a.addOrUpdateTransientModifier(new AttributeModifier(id, v, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    // a cada tick: segura o "frio do jogo" (o jogo tira 2 por tick fora da neve em po)
    static void everyTick(ServerPlayer p, SnowCoat c) {
        if (c.chill <= 0) return;
        int target = (int) c.chill;
        if (p.getTicksFrozen() < target) p.setTicksFrozen(Math.min(target, p.getTicksFrozen() + 3));
    }
}
