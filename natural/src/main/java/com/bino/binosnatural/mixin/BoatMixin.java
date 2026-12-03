package com.bino.binosnatural.mixin;

import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.ocean.Waves;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

// O barco boia na onda (02/12). O barco do jogo procura a agua pelos blocos; no mar aberto trocamos a "altura da agua"
// dele pela altura da onda: no vale ele desce (antes achava que estava afundado), na crista ele sobe acima dos blocos
// (antes achava que estava no ar). Depois da flutuacao do jogo, uma mola leva o barco para a onda (ondas grandes sobem
// rapido demais para a flutuacao do jogo acompanhar). Na tempestade a agua empurra o barco e, numa crista muito
// inclinada, pode jogar quem esta nele na agua. A inclinacao do barco e' so desenho (client/BoatTilt).
@Mixin(Boat.class)
public abstract class BoatMixin extends Entity {
    @Shadow private double waterLevel;
    @Shadow private Boat.Status status;

    public BoatMixin(EntityType<?> type, Level level) { super(type, level); }

    @Unique
    private double binosnatural$surface() {
        if (!NaturalConfig.waves() || !NaturalConfig.physics()) return Double.NaN;
        double y = getY();
        int sea = level().getSeaLevel();
        if (y < sea - 6 || y > sea + 6) return Double.NaN;
        return Waves.surface(level(), getX(), getZ(), 0f);
    }

    @Inject(method = "checkInWater", at = @At("RETURN"), cancellable = true)
    private void binosnatural$inWave(CallbackInfoReturnable<Boolean> cir) {
        double s = binosnatural$surface();
        if (Double.isNaN(s)) return;
        AABB box = getBoundingBox();
        waterLevel = s;
        cir.setReturnValue(box.minY < s);
    }

    @Inject(method = "isUnderwater", at = @At("RETURN"), cancellable = true)
    private void binosnatural$underWave(CallbackInfoReturnable<Boat.Status> cir) {
        double s = binosnatural$surface();
        if (Double.isNaN(s)) return;
        cir.setReturnValue(getBoundingBox().maxY < s - 0.001 ? Boat.Status.UNDER_WATER : null);
    }

    @Inject(method = "floatBoat", at = @At("TAIL"))
    private void binosnatural$ride(CallbackInfo ci) {
        if (status != Boat.Status.IN_WATER && status != Boat.Status.UNDER_WATER && status != Boat.Status.IN_AIR) return;
        double s = binosnatural$surface();
        if (Double.isNaN(s)) return;
        double target = s - 0.12;   // o casco afunda um pouco
        double off = target - getY();
        if (status == Boat.Status.IN_AIR && off < -0.6) return;   // pulou de uma crista: deixa cair
        Waves.State st = Waves.state(level(), 0f);
        Vec3 v = getDeltaMovement();
        double vy = v.y * 0.5 + off * 0.35;
        double ca = Math.max(0, Waves.columnAmp(level(), getX(), getZ()));
        double[] fl = Waves.flow(st, getX(), getZ(), ca);
        double push = 0.003 * (0.2 + st.storm * 1.8);
        setDeltaMovement(v.x + fl[0] * push, vy, v.z + fl[1] * push);

        // tempestade: crista muito inclinada pode derrubar quem esta no barco
        if (!level().isClientSide && st.storm > 0.7f && NaturalConfig.stormEject() && isVehicle()) {
            double hx = Waves.surface(level(), getX() + 1, getZ(), 0f) - Waves.surface(level(), getX() - 1, getZ(), 0f);
            double hz = Waves.surface(level(), getX(), getZ() + 1, 0f) - Waves.surface(level(), getX(), getZ() - 1, 0f);
            double slope = Math.sqrt(hx * hx + hz * hz) / 2;   // tangente da inclinacao
            if (!Double.isNaN(slope) && slope > 0.55 && random.nextFloat() < 0.004f * st.storm) {
                List<Entity> riders = List.copyOf(getPassengers());
                ejectPassengers();
                for (Entity r : riders) {
                    r.setDeltaMovement(r.getDeltaMovement().add(-hx * 0.25 + Mth.nextDouble(random, -0.1, 0.1), 0.45, -hz * 0.25 + Mth.nextDouble(random, -0.1, 0.1)));
                    r.hurtMarked = true;
                }
            }
        }
    }

    // (03/12) sair do bote no mar aberto: o jogo poe o jogador EM CIMA do barco, e com o barco subindo e descendo na
    // onda o jogador ficava travado nele. Aqui ele sai pelo lado, na agua, longe do casco.
    @Inject(method = "getDismountLocationForPassenger", at = @At("RETURN"), cancellable = true, require = 0)
    private void binosnatural$dismountBeside(net.minecraft.world.entity.LivingEntity passenger, CallbackInfoReturnable<Vec3> cir) {
        double s = binosnatural$surface();
        if (Double.isNaN(s)) return;
        Vec3 out = cir.getReturnValue();
        // o jogo achou chao do lado (praia, pedra): deixa
        if (out != null && (Math.abs(out.x - getX()) > 0.6 || Math.abs(out.z - getZ()) > 0.6)) return;
        Vec3 side = getCollisionHorizontalEscapeVector(getBbWidth() * Mth.SQRT_OF_TWO, passenger.getBbWidth(), passenger.getYRot());
        cir.setReturnValue(new Vec3(getX() + side.x, Math.max(s - 0.6, getY() - 0.4), getZ() + side.z));
    }
}
