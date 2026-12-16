package com.bino.binoschristmas.lights;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Como o pisca-pisca e colocado (servidor):
//   1) clique direito com o pisca-pisca numa cerca/muro/grade ou na face de um bloco: cria o no e o cabo fica na sua mao
//   2) clique direito em outro lugar: o cabo prende la (gasta 1 pisca-pisca). Clicar no proprio no de novo solta o cabo
//   3) tesoura no no: corta todos os cabos dele (os pisca-piscas caem). Soco no no: arranca o no
//   4) agachado + mao vazia no no: troca o jeito de piscar
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class LightsServer {
    private LightsServer() {}

    private static final Map<UUID, UUID> PENDING = new HashMap<>();   // jogador -> no de onde o cabo sai

    public static final String[] MODE_KEYS = {"alternate", "steady", "chase", "twinkle", "breathe"};

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        ItemStack stack = e.getItemStack();
        if (!stack.is(ChristmasRegistry.CHRISTMAS_LIGHTS.get())) return;
        Level level = e.getLevel();
        BlockPos pos = e.getPos();
        BlockState s = level.getBlockState(pos);
        Direction face = e.getFace();
        boolean post = LightsKnotEntity.isPost(s);
        if (!post && (face == null || !s.isFaceSturdy(level, pos, face))) return;   // lugar que nao segura
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide) return;
        Direction f = post ? null : face;
        LightsKnotEntity knot = findKnot(level, pos, f);
        if (knot == null) {
            knot = LightsKnotEntity.create(level, pos, f);
            level.addFreshEntity(knot);
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 1f, 1.2f);
        }
        use(e.getEntity(), stack, knot);
    }

    public static LightsKnotEntity findKnot(Level level, BlockPos pos, Direction face) {
        Vec3 p = LightsKnotEntity.attachPoint(pos, face);
        for (LightsKnotEntity k : level.getEntitiesOfClass(LightsKnotEntity.class, new AABB(p, p).inflate(0.4))) {
            if (k.anchor().equals(pos) && k.face() == face) return k;
        }
        return null;
    }

    // clique com o pisca-pisca num no (novo ou ja existente)
    static void use(Player player, ItemStack stack, LightsKnotEntity knot) {
        UUID from = PENDING.get(player.getUUID());
        LightsKnotEntity start = from == null ? null : knot(player.level(), from);
        if (start == null) {   // comecar um cabo aqui
            PENDING.put(player.getUUID(), knot.getUUID());
            knot.setHolder(player.getId());
            return;
        }
        if (start == knot) {   // clicou no mesmo no: desiste do cabo
            dropPending(player);
            return;
        }
        if (start.attach().distanceTo(knot.attach()) > LightsKnotEntity.MAX_LENGTH) {
            player.displayClientMessage(Component.translatable("message.binoschristmas.too_far"), true);
            knot.discardIfEmpty();   // no recem-criado que nao serviu
            return;
        }
        if (!start.linkedTo(knot)) {
            start.addLink(knot);
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.LIGHTS);   // missao
            if (!player.getAbilities().instabuild) stack.shrink(1);
            player.level().playSound(null, knot.getX(), knot.getY(), knot.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8f, 1.5f);
        }
        dropPending(player);
        // continua puxando o cabo a partir do no novo (pendurar varios em sequencia), se ainda tiver pisca-pisca
        if (!stack.isEmpty()) {
            PENDING.put(player.getUUID(), knot.getUUID());
            knot.setHolder(player.getId());
        }
    }

    static InteractionResult interactKnot(Player player, InteractionHand hand, LightsKnotEntity knot) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.is(ChristmasRegistry.CHRISTMAS_LIGHTS.get())) { use(player, stack, knot); return InteractionResult.CONSUME; }
        if (stack.is(Items.SHEARS)) {
            knot.breakAll(!player.getAbilities().instabuild);
            stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            return InteractionResult.CONSUME;
        }
        int dye = dyeColor(stack);
        if (dye >= 0) { paint(player, stack, knot, -1, dye); return InteractionResult.CONSUME; }
        if (stack.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (player.isShiftKeyDown()) { cycle(player, knot); return InteractionResult.CONSUME; }
            if (PENDING.containsKey(player.getUUID())) { dropPending(player); return InteractionResult.CONSUME; }
        }
        return InteractionResult.PASS;
    }

    // corante -> cor do pisca-pisca (-1 = nao e corante que serve). Preto volta ao colorido original
    public static int dyeColor(ItemStack s) {
        if (s.is(Items.BLACK_DYE)) return 0;
        if (s.is(Items.RED_DYE)) return 1;
        if (s.is(Items.YELLOW_DYE)) return 2;
        if (s.is(Items.GREEN_DYE) || s.is(Items.LIME_DYE)) return 3;
        if (s.is(Items.BLUE_DYE) || s.is(Items.LIGHT_BLUE_DYE)) return 4;
        if (s.is(Items.WHITE_DYE)) return 5;
        return -1;
    }

    static void cycle(Player player, LightsKnotEntity knot) {
        knot.cycleMode();
        player.displayClientMessage(Component.translatable("message.binoschristmas.mode",
                Component.translatable("mode.binoschristmas." + MODE_KEYS[knot.mode()])), true);
        player.level().playSound(null, knot.getX(), knot.getY(), knot.getZ(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5f, 1.6f);
    }

    // link = -1 pinta tudo que encosta no no; senao so aquele cabo
    static void paint(Player player, ItemStack dyeStack, LightsKnotEntity knot, int link, int color) {
        if (link < 0) knot.dyeAll(color); else knot.dye(link, color);
        if (!player.getAbilities().instabuild) dyeStack.shrink(1);
        player.level().playSound(null, knot.getX(), knot.getY(), knot.getZ(), SoundEvents.DYE_USE, SoundSource.PLAYERS, 1f, 1f);
    }

    // clique num cabo (olhando para o fio, nao para o no): mandado pelo cliente (LightsClient)
    public static void onCable(net.minecraft.server.level.ServerPlayer p, int knotId, int link, boolean paint) {
        if (!(p.level().getEntity(knotId) instanceof LightsKnotEntity k) || k.attach().distanceToSqr(p.position()) > (LightsKnotEntity.MAX_LENGTH + 6) * (LightsKnotEntity.MAX_LENGTH + 6)) return;
        if (link < 0 || link >= k.links().size()) return;
        if (paint) {
            ItemStack s = p.getMainHandItem();
            int c = dyeColor(s);
            if (c >= 0) paint(p, s, k, link, c);
        } else if (p.getMainHandItem().isEmpty()) cycle(p, k);
    }

    private static LightsKnotEntity knot(Level level, UUID id) {
        return level instanceof ServerLevel sl && sl.getEntity(id) instanceof LightsKnotEntity k && k.isAlive() ? k : null;
    }

    // solta o cabo que o jogador esta segurando (nao gasta nada)
    static void dropPending(Player player) {
        UUID id = PENDING.remove(player.getUUID());
        if (id == null) return;
        LightsKnotEntity k = knot(player.level(), id);
        if (k != null) { k.setHolder(-1); k.discardIfEmpty(); }
    }

    static void dropPendingOf(LightsKnotEntity knot) {
        PENDING.values().removeIf(id -> id.equals(knot.getUUID()));
    }

    // cabo na mao: cai se o jogador se afastar demais ou largar o pisca-pisca
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 5 != 0) return;
        UUID id = PENDING.get(p.getUUID());
        if (id == null) return;
        LightsKnotEntity k = knot(p.level(), id);
        boolean holding = p.getMainHandItem().is(ChristmasRegistry.CHRISTMAS_LIGHTS.get()) || p.getOffhandItem().is(ChristmasRegistry.CHRISTMAS_LIGHTS.get());
        if (k == null || !holding || k.attach().distanceTo(p.position()) > LightsKnotEntity.MAX_LENGTH + 4) dropPending(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) { dropPending(e.getEntity()); }

    @SubscribeEvent
    public static void onChangeDim(PlayerEvent.PlayerChangedDimensionEvent e) { PENDING.remove(e.getEntity().getUUID()); }
}
