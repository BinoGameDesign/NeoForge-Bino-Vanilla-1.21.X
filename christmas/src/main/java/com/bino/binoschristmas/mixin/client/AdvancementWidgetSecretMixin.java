package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.SecretsClient;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

// (23/12) missoes secretas do Christmas+: enquanto nao saem, aparecem como "???" com um papel no lugar do icone,
// e o texto diz para clicar e receber a carta com a dica (Secrets / SecretsClient).
// require = 0: se a Mojang mudar a tela, as secretas so aparecem normais, sem derrubar o jogo.
@Mixin(AdvancementWidget.class)
public abstract class AdvancementWidgetSecretMixin {
    @Shadow @Final private AdvancementNode advancementNode;
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private int width;
    @Shadow @Final @Mutable private FormattedCharSequence title;
    @Shadow @Final @Mutable private List<FormattedCharSequence> description;
    @Shadow @Nullable private AdvancementProgress progress;
    @Unique private FormattedCharSequence binoschristmas$title;
    @Unique private List<FormattedCharSequence> binoschristmas$description;

    @Unique
    private boolean binoschristmas$hidden() {
        var id = advancementNode.holder().id();
        return id.getNamespace().equals(BinosChristmas.MOD_ID) && SecretsClient.isSecret(id.getPath()) && (progress == null || !progress.isDone());
    }

    @Inject(method = "setProgress", at = @At("TAIL"), require = 0)
    private void binoschristmas$secret(AdvancementProgress p, CallbackInfo ci) {
        var id = advancementNode.holder().id();
        if (!id.getNamespace().equals(BinosChristmas.MOD_ID) || !SecretsClient.isSecret(id.getPath())) return;
        if (binoschristmas$title == null) { binoschristmas$title = title; binoschristmas$description = description; }
        boolean hidden = binoschristmas$hidden();
        title = hidden ? Component.literal("???").getVisualOrderText() : binoschristmas$title;
        description = hidden ? minecraft.font.split(Component.translatable("advancements.binoschristmas.secret.locked").withStyle(ChatFormatting.GRAY),
                Math.max(120, width - 30)) : binoschristmas$description;
    }

    @Inject(method = "drawHover", at = @At("HEAD"), require = 0)
    private void binoschristmas$hover(GuiGraphics g, int x, int y, float fade, int w, int h, CallbackInfo ci) {
        if (binoschristmas$hidden()) SecretsClient.hovered(advancementNode.holder().id().getPath());
    }

    @ModifyArg(method = {"draw", "drawHover"}, require = 0, index = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;II)V"))
    private ItemStack binoschristmas$icon(ItemStack s) { return binoschristmas$hidden() ? new ItemStack(Items.PAPER) : s; }
}
