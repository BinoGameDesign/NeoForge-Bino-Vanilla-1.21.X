package com.bino.binoschristmas.present;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

// Tear para a caixa de presente, igual as bandeiras: caixa no espaco da esquerda, corante no do meio, escolhe o que
// pintar na grade e pega o resultado (gasta 1 corante). Opcoes: papel, fita, as estampas (na cor do corante) e
// "tirar estampa" (nao gasta corante). So muda o visual da caixa; o que tem dentro continua igual.
public class PresentLoomMenu extends AbstractContainerMenu {
    // (10/12) o Bino tirou as estampas: no tear so se troca a cor do papel e a da fita (laco) com corante
    public static final int PAPER = 0, RIBBON = 1, CLEAR = -1;
    public static final int OPTIONS = 2;

    private final ContainerLevelAccess access;
    private final DataSlot selected = DataSlot.standalone();
    final Container input = new SimpleContainer(2) {
        @Override public void setChanged() { super.setChanged(); slotsChanged(this); }
    };
    private final ResultContainer result = new ResultContainer();

    public PresentLoomMenu(int id, Inventory inv) { this(id, inv, ContainerLevelAccess.NULL); }

    public PresentLoomMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(ChristmasRegistry.PRESENT_LOOM.get(), id);
        this.access = access;
        // mesmas posicoes do tear do jogo (o fundo da tela e o do tear)
        addSlot(new Slot(input, 0, 13, 26) { @Override public boolean mayPlace(ItemStack s) { return s.getItem() instanceof PresentItem; } });
        addSlot(new Slot(input, 1, 33, 26) { @Override public boolean mayPlace(ItemStack s) { return s.getItem() instanceof DyeItem; } });
        addSlot(new Slot(result, 0, 143, 58) {
            @Override public boolean mayPlace(ItemStack s) { return false; }
            @Override public void onTake(Player p, ItemStack s) {
                input.removeItem(0, 1);
                if (selected.get() != CLEAR) input.removeItem(1, 1);
                access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.UI_LOOM_TAKE_RESULT, SoundSource.BLOCKS, 1f, 1f));
                setupResult();
                if (p instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.PRESENT);   // missao
                super.onTake(p, s);
            }
        });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 84 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, 142));
        addDataSlot(selected);
        selected.set(-1);
    }

    public int selected() { return selected.get(); }
    public ItemStack present() { return input.getItem(0); }
    public ItemStack dye() { return input.getItem(1); }

    // o embrulho que sai se aplicar a opcao "opt" com o corante atual (null = nao da)
    public Wrap preview(int opt) {
        ItemStack box = present();
        if (box.isEmpty() || opt < 0 || opt >= OPTIONS) return null;
        Wrap w = box.getOrDefault(ChristmasRegistry.WRAP.get(), Wrap.DEFAULT).clamp();
        if (opt == CLEAR) return w.pattern() == 0 ? null : new Wrap(w.paper(), 0, w.patternColor(), w.ribbon());
        if (!(dye().getItem() instanceof DyeItem d)) return null;
        int c = d.getDyeColor().getId();
        if (opt == PAPER) return new Wrap(c, 0, w.patternColor(), w.ribbon());
        if (opt == RIBBON) return new Wrap(w.paper(), 0, w.patternColor(), c);
        return new Wrap(w.paper(), opt - 1, c, w.ribbon());
    }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        if (id < 0 || id >= OPTIONS) return false;
        selected.set(id);
        setupResult();
        return true;
    }

    @Override
    public void slotsChanged(Container c) {
        if (c == input) setupResult();
        super.slotsChanged(c);
    }

    private void setupResult() {
        Wrap w = preview(selected.get());
        if (w == null) { result.setItem(0, ItemStack.EMPTY); }
        else {
            ItemStack out = present().copyWithCount(1);
            out.set(ChristmasRegistry.WRAP.get(), w);
            result.setItem(0, out);
        }
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        if (index == 2) {   // resultado -> inventario
            if (!moveItemStackTo(s, 3, 39, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(s, copy);
        } else if (index < 2) {
            if (!moveItemStackTo(s, 3, 39, false)) return ItemStack.EMPTY;
        } else if (s.getItem() instanceof PresentItem) {
            if (!moveItemStackTo(s, 0, 1, false)) return ItemStack.EMPTY;
        } else if (s.getItem() instanceof DyeItem) {
            if (!moveItemStackTo(s, 1, 2, false)) return ItemStack.EMPTY;
        } else if (index < 30) {
            if (!moveItemStackTo(s, 30, 39, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(s, 3, 30, false)) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        if (s.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(p, s);
        return copy;
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        access.execute((level, pos) -> clearContainer(p, input));
    }

    @Override
    public boolean stillValid(Player p) { return stillValid(access, p, Blocks.LOOM); }
}
