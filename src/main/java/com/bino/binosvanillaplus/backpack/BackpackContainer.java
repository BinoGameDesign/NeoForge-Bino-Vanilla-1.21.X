package com.bino.binosvanillaplus.backpack;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.function.Predicate;
import java.util.function.Supplier;

// Os 27 espacos da mochila. Os itens moram DENTRO do item da mochila (componente "container" do jogo), entao a
// mochila leva tudo junto para onde for: chao, tumulo, bau, outro jogador. A janela edita o item onde ele estiver
// (nas costas ou no bloco colocado no chao); 'still' diz se a janela continua valendo.
public class BackpackContainer extends SimpleContainer {
    public static final int SIZE = 27;
    private final Supplier<ItemStack> stack;
    private final Predicate<Player> still;
    private final Runnable changed;
    private boolean loading;

    public BackpackContainer(Supplier<ItemStack> stack, Predicate<Player> still, Runnable changed) {
        super(SIZE);
        this.stack = stack;
        this.still = still;
        this.changed = changed;
        loading = true;
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        stack.get().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        for (int i = 0; i < SIZE; i++) setItem(i, items.get(i));
        loading = false;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (loading) return;
        ItemStack s = stack.get();
        if (s.isEmpty() || !(s.getItem() instanceof BackpackItem)) return;
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) items.set(i, getItem(i).copy());
        s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        if (changed != null) changed.run();
    }

    @Override
    public boolean stillValid(Player p) { return still.test(p); }

    /** mochila dentro de mochila nao */
    @Override
    public boolean canPlaceItem(int slot, ItemStack s) { return !(s.getItem() instanceof BackpackItem); }
}
