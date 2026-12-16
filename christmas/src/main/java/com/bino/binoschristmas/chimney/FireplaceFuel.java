package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.BinosChristmas;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;

// (15/12) Tela imersiva da lareira (FireplaceScene, no cliente): o jogador escolhe quantas tabuas e confirma; aqui o
// servidor tira as tabuas do inventario e poe a lenha (cada tabua = FireplaceBlockEntity.TICKS_PER_PLANK).
public final class FireplaceFuel {
    private FireplaceFuel() {}

    public record Add(BlockPos pos, int planks) implements CustomPacketPayload {
        public static final Type<Add> TYPE = new Type<>(BinosChristmas.id("fireplace_fuel"));
        public static final StreamCodec<ByteBuf, Add> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Add::pos, ByteBufCodecs.VAR_INT, Add::planks, Add::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static int planks(Player p) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ItemTags.PLANKS)) n += inv.getItem(i).getCount();
        return n;
    }

    public static void onAdd(ServerPlayer p, Add m) {
        var level = p.serverLevel();
        BlockPos pos = m.pos();
        if (p.distanceToSqr(pos.getCenter()) > 8 * 8 || !level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof FireplaceBlockEntity fire)) return;
        boolean creative = p.getAbilities().instabuild;
        int want = Math.max(1, Math.min(64, m.planks()));
        if (!creative) want = Math.min(want, planks(p));
        int n = fire.addFuel(want);
        if (n > 0) com.bino.binoschristmas.missions.Missions.award(p, com.bino.binoschristmas.missions.Missions.FIREPLACE);   // missao: lareira acesa
        if (n <= 0) return;
        if (!creative) {   // tira as tabuas (de qualquer madeira), comecando pela mao
            int left = n;
            var inv = p.getInventory();
            int sel = inv.selected;
            for (int k = -1; k < inv.getContainerSize() && left > 0; k++) {
                int i = k < 0 ? sel : k;
                if (k >= 0 && i == sel) continue;
                var st = inv.getItem(i);
                if (!st.is(ItemTags.PLANKS)) continue;
                int take = Math.min(left, st.getCount());
                st.shrink(take); left -= take;
            }
        }
        level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 0.9f);
    }
}
