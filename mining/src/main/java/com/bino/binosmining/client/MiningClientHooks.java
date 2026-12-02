package com.bino.binosmining.client;

import net.minecraft.client.gui.screens.Screen;

import java.util.function.Function;
import java.util.function.Predicate;

// Ganchos do lado do cliente para outros mods do conjunto (ver MiningHooks).
public final class MiningClientHooks {
    private MiningClientHooks() {}

    // botao "Receitas+" na cena da bancada: abre o navegador de receitas do Vanilla+ (null = sem botao)
    public static Function<Screen, Screen> recipeBrowser = null;
    public static Predicate<Screen> isRecipeBrowser = s -> false;

    // cenas de outros mods do conjunto que tambem escondem a mao em primeira pessoa (o Vanilla+ liga a cena do bau)
    public static java.util.function.BooleanSupplier extraHideHands = () -> false;

    /** alguma cena esta desenhando os proprios bracos? (esconde a mao do jogo e a de mods como o Punchy) */
    public static boolean hideHands() {
        return com.bino.binosmining.client.lapidary.LapidaryScene.active()
                || com.bino.binosmining.client.bench.BenchScene.active()
                || extraHideHands.getAsBoolean();
    }
}
