package com.bino.binoschristmas.mixin;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// (16/12) o jogo tambem congela agua sozinho (tempo do bioma): em vez de virar gelo pronto, vira gelo FINO e passa
// pelos estados (fino -> novo -> firme -> gelo) como o nosso congelamento
@Mixin(ServerLevel.class)
public abstract class VanillaFreezeMixin {
    @ModifyArg(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            index = 1, require = 0)
    private BlockState binos$thinIceFirst(BlockState state) {
        return state.is(Blocks.ICE) ? ChristmasRegistry.THIN_ICE.get().defaultBlockState() : state;
    }
}
