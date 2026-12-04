package com.bino.binoschristmas;

import com.bino.binoschristmas.cane.CandyBallEntity;
import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.cane.GingerbreadEffect;
import com.bino.binoschristmas.lights.LightsItem;
import com.bino.binoschristmas.lights.LightsKnotEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Todos os registros do Christmas+
public final class ChristmasRegistry {
    private ChristmasRegistry() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BinosChristmas.MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, BinosChristmas.MOD_ID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, BinosChristmas.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BinosChristmas.MOD_ID);

    // ------------------------------------------------------------------ itens
    // pisca-pisca: cada conexao gasta 1
    public static final DeferredItem<LightsItem> CHRISTMAS_LIGHTS = ITEMS.register("christmas_lights",
            () -> new LightsItem(new Item.Properties().stacksTo(64)));
    // bengala doce: um pouco mais fraca que a espada de diamante (6,5 contra 7), drop do Krampus
    public static final DeferredItem<CandyCaneItem> CANDY_CANE = ITEMS.register("candy_cane",
            () -> new CandyCaneItem(CandyCaneItem.TIER, new Item.Properties()
                    .attributes(SwordItem.createAttributes(CandyCaneItem.TIER, 3, -2.4f))
                    .rarity(net.minecraft.world.item.Rarity.EPIC)));

    // ------------------------------------------------------------------ entidades
    public static final DeferredHolder<EntityType<?>, EntityType<LightsKnotEntity>> LIGHTS_KNOT = ENTITIES.register("lights_knot",
            () -> EntityType.Builder.<LightsKnotEntity>of(LightsKnotEntity::new, MobCategory.MISC)
                    .sized(0.3125f, 0.3125f).clientTrackingRange(10).updateInterval(10).build("lights_knot"));
    public static final DeferredHolder<EntityType<?>, EntityType<CandyBallEntity>> CANDY_BALL = ENTITIES.register("candy_ball",
            () -> EntityType.Builder.<CandyBallEntity>of(CandyBallEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(8).updateInterval(1).build("candy_ball"));

    // ------------------------------------------------------------------ efeito
    public static final DeferredHolder<MobEffect, GingerbreadEffect> GINGERBREAD = EFFECTS.register("gingerbread", GingerbreadEffect::new);

    // ------------------------------------------------------------------ aba do criativo
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("christmas", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.binoschristmas"))
            .icon(() -> CANDY_CANE.get().getDefaultInstance())
            .displayItems((params, out) -> {
                out.accept(CHRISTMAS_LIGHTS.get());
                out.accept(CANDY_CANE.get());
            }).build());

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EFFECTS.register(bus);
        TABS.register(bus);
    }
}
