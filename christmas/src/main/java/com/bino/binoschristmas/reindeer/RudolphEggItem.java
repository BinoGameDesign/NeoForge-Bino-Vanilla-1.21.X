package com.bino.binoschristmas.reindeer;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

// Ovo do Rudolph (criativo, para testar): nasce uma rena ja com o nariz vermelho
public class RudolphEggItem extends Item {
    public RudolphEggItem(Properties p) { super(p); }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel sl)) return InteractionResult.SUCCESS;
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        ReindeerEntity r = ChristmasRegistry.REINDEER.get().spawn(sl, ctx.getItemInHand(), ctx.getPlayer(), pos, MobSpawnType.SPAWN_EGG, true, false);
        if (r != null) {
            r.setRudolph(true);
            // quem usa o ovo ve a cena de descoberta de novo (para testar)
            if (ctx.getPlayer() != null) ctx.getPlayer().getPersistentData().getCompound(ReindeerEntity.PERSISTED).remove("binoschristmas_met_rudolph");
            if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
