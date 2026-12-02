package com.bino.binosmining.mixin.client;

import com.bino.binosmining.client.MiningClientHooks;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Compatibilidade com o Punchy (opcional): durante as nossas cenas o item que o Punchy desenha na mao vira "nada".
// (o PunchyArmHideMixin esconde o braco; o item e' escolhido aqui). @Pseudo + require = 0: sem o Punchy nao faz nada.
@Pseudo
@Mixin(targets = "punchy.client.animation.PunchyAnimationManager", remap = false)
public class PunchyHeldItemHideMixin {
    @Inject(method = "resolveRenderStack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/HumanoidArm;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void binosmining$noItemInScene(CallbackInfoReturnable<ItemStack> cir) {
        if (MiningClientHooks.hideHands()) cir.setReturnValue(ItemStack.EMPTY);
    }
}
