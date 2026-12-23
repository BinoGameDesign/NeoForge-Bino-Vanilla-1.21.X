package com.bino.binoschristmas.mixin.client;

import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AdvancementWidget.class)
public interface AdvancementWidgetAccessor {
    @Accessor("x") int binoschristmas$x();
    @Accessor("y") int binoschristmas$y();
    @Accessor("progress") net.minecraft.advancements.AdvancementProgress binoschristmas$progress();
}
