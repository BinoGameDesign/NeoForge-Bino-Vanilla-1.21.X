package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.client.leaves.LeafParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// (14/12) folhas do jogo soltam folhinhas caindo (cerejeira nao: o jogo ja solta as petalas dela)
@Mixin(LeavesBlock.class)
public class LeavesFallMixin {
    @Inject(method = "animateTick", at = @At("TAIL"))
    private void binoschristmas$fall(BlockState s, Level level, BlockPos pos, RandomSource r, CallbackInfo ci) {
        LeafParticles.fromLeaves(s, level, pos, r);
    }
}
