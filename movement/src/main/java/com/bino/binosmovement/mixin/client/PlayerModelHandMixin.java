package com.bino.binosmovement.mixin.client;

import com.bino.binosmovement.client.anim.Joint;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// o PlayerModel tem o proprio translateToHand (bracos finos): o item segue o antebraco tambem nele
@Mixin(PlayerModel.class)
public abstract class PlayerModelHandMixin {
    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void binosmovement$hand(HumanoidArm side, PoseStack ps, CallbackInfo ci) {
        PlayerModel<?> m = (PlayerModel<?>) (Object) this;
        Joint.toHand(ps, side == HumanoidArm.RIGHT ? m.rightArm : m.leftArm);
    }
}
