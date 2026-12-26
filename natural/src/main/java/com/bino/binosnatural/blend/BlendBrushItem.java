package com.bino.binosnatural.blend;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ParticleUtils;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

// Pincel de transicao: liga a mistura num bloco natural que o jogador colocou; agachado, desliga (no terreno tambem).
class BlendBrushItem extends Item {
    BlendBrushItem(Properties p) { super(p); }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Level level = c.getLevel();
        BlockPos pos = c.getClickedPos();
        Player player = c.getPlayer();
        boolean on = player == null || !player.isSecondaryUseActive();
        if (!Blends.NATURAL.contains(level.getBlockState(pos).getBlock()) || Blends.off(level, pos) != on) return InteractionResult.PASS;
        if (player != null && !player.mayUseItemAt(pos, c.getClickedFace(), c.getItemInHand())) return InteractionResult.FAIL;
        if (level instanceof ServerLevel server) Blends.setOff(server, pos, !on);
        else ParticleUtils.spawnParticlesOnBlockFaces(level, pos, on ? ParticleTypes.WAX_ON : ParticleTypes.WAX_OFF, UniformInt.of(1, 2));
        level.playSound(player, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 1, on ? 1 : 0.8f);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.binosnatural.transition_brush.use").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.binosnatural.transition_brush.sneak").withStyle(ChatFormatting.GRAY));
    }
}
