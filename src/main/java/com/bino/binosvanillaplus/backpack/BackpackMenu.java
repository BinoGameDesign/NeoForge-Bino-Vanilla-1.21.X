package com.bino.binosvanillaplus.backpack;

import com.bino.binosvanillaplus.menu.ModMenuTypes;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Janela da mochila: 3 linhas de 9 (como um bau do jogo) + o inventario do jogador embaixo.
public class BackpackMenu extends AbstractContainerMenu {
    private final Container pack;

    /** cliente */
    public BackpackMenu(int id, Inventory inv) { this(id, inv, new SimpleContainer(BackpackContainer.SIZE)); }

    public BackpackMenu(int id, Inventory inv, Container pack) {
        super(ModMenuTypes.BACKPACK.get(), id);
        this.pack = pack;
        pack.startOpen(inv.player);
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++)
                addSlot(new Slot(pack, c + r * 9, 8 + c * 18, 18 + r * 18) {
                    @Override public boolean mayPlace(ItemStack s) { return !(s.getItem() instanceof BackpackItem); }
                });
        int y0 = 3 * 18 + 31;   // igual ao bau de 3 linhas do jogo
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, y0 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, y0 + 58));
    }

    @Override
    public boolean stillValid(Player p) { return pack.stillValid(p); }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        int n = BackpackContainer.SIZE;
        if (index < n) {
            if (!moveItemStackTo(s, n, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (s.getItem() instanceof BackpackItem || !moveItemStackTo(s, 0, n, false)) return ItemStack.EMPTY;
        }
        if (s.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        pack.stopOpen(p);
    }
}
