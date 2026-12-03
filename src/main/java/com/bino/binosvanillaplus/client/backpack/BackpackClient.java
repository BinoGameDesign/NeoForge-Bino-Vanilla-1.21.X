package com.bino.binosvanillaplus.client.backpack;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.backpack.BackpackBlockEntity;
import com.bino.binosvanillaplus.backpack.BackpackItem;
import com.bino.binosvanillaplus.block.ModBlocks;
import com.bino.binosvanillaplus.item.ModItems;
import com.bino.binosvanillaplus.menu.ModMenuTypes;
import com.bino.binosvanillaplus.network.InventoryActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

// Mochila no cliente: tecla B, tela, cor (tingida) e o desenho nas costas.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public final class BackpackClient {
    private BackpackClient() {}

    public static final KeyMapping OPEN = new KeyMapping("key.binosvanillaplus.backpack", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.binosvanillaplus");

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent e) { e.register(OPEN); }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent e) { e.register(ModMenuTypes.BACKPACK.get(), BackpackScreen::new); }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick())
            if (mc.player != null && mc.screen == null) PacketDistributor.sendToServer(new InventoryActionPayload(InventoryActionPayload.BACKPACK));
    }

    /** a cor da mochila (tingida ou o marrom padrao) */
    public static int color(ItemStack s) { return DyedItemColor.getOrDefault(s, BackpackItem.DEFAULT_COLOR) | 0xFF000000; }

    // (03/12, pedido do Bino) tingimento DESLIGADO por enquanto: a cor marrom ja esta no PNG e o modelo nao tem faces
    // tingidas. Para religar: voltar os @SubscribeEvent abaixo, os "tintindex" no modelo e a tag minecraft:dyeable.
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((s, tint) -> tint == 0 ? color(s) : 0xFFFFFFFF, ModItems.BACKPACK.get());
    }

    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> {
            if (tint != 0) return 0xFFFFFFFF;
            if (level != null && pos != null && level.getBlockEntity(pos) instanceof BackpackBlockEntity be && !be.pack().isEmpty()) return color(be.pack());
            return BackpackItem.DEFAULT_COLOR;
        }, ModBlocks.BACKPACK.get());
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers e) {
        for (PlayerSkin.Model model : e.getSkins())
            if (e.getSkin(model) instanceof PlayerRenderer r) r.addLayer(new BackpackLayer(r));
    }
}
