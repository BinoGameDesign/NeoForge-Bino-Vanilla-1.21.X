package com.bino.binoschristmas.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.UsernameCache;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

// Golem de Neve: dono (quem constroi), comida, pa da sentinela, derretimento aos poucos, reacoes e treno.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class GolemEvents {
    private GolemEvents() {}

    // animacoes curtas (o jogo manda o numero para quem ve o golem; o cliente toca a animacao)
    public static final byte ANIM_HAPPY = 90, ANIM_HURT = 91, ANIM_GREET = 92, ANIM_CURIOUS = 93, ANIM_THROW = 94,
            ANIM_LAUGH = 95, ANIM_WAKE = 96, ANIM_HOP = 97, ANIM_BUILD = 98, ANIM_SHIVER = 99;

    public static void anim(SnowGolem g, byte id) { g.level().broadcastEntityEvent(g, id); }

    // quem acabou de colocar uma abobora (o golem que nascer ali na hora e dele)
    private record Placed(BlockPos pos, long time, UUID who) {}
    private static final Map<UUID, Placed> PUMPKINS = new HashMap<>();
    // pa: jogador escolhendo o posto de um golem
    private record Picking(UUID golem, long until) {}
    private static final Map<UUID, Picking> PICKING = new HashMap<>();

    private static boolean melting;   // dano de derretimento nosso (deixa passar)

    // ------------------------------------------------------------------ nascer / carregar

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent e) {
        if (!(e.getEntity() instanceof SnowGolem g) || e.getLevel().isClientSide) return;
        if (com.bino.binoschristmas.krampus.EvilSnowman.is(g)) { com.bino.binoschristmas.krampus.EvilSnowman.install(g); return; }   // boneco do Krampus: outra IA
        GolemGoals.install(g);
        GolemData d = GolemData.of(g);
        if (!e.loadedFromDisk() && d.owner == null && d.mode == GolemData.WILD) {
            long now = e.getLevel().getGameTime();
            BlockPos vil = VillageGolems.claim(g.blockPosition());
            if (vil != null) { d.mode = GolemData.VILLAGE; d.village = vil; }
            else {
                for (Iterator<Placed> it = PUMPKINS.values().iterator(); it.hasNext(); ) {
                    Placed p = it.next();
                    if (now - p.time > 4) { it.remove(); continue; }
                    if (p.pos.distSqr(g.blockPosition()) <= 9) {
                        d.owner = p.who; d.mode = GolemData.FOLLOW; it.remove();
                        if (g.level().getPlayerByUUID(p.who) instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.GOLEM);   // missao
                        break;
                    }
                }
            }
        }
        refresh(g);
    }

    static void refresh(SnowGolem g) {
        GolemData d = GolemData.of(g);
        GolemDuck.set(g, GolemDuck.SENTINEL, d.mode == GolemData.SENTINEL);
        GolemDuck.set(g, GolemDuck.VILLAGE, d.mode == GolemData.VILLAGE);
    }

    @SubscribeEvent
    public static void clickBlock(PlayerInteractEvent.RightClickBlock e) {
        Player p = e.getEntity();
        if (p.level().isClientSide) return;
        ItemStack s = e.getItemStack();
        if (s.is(Items.CARVED_PUMPKIN) || s.is(Items.JACK_O_LANTERN)) {
            PUMPKINS.put(p.getUUID(), new Placed(e.getPos().relative(e.getFace() != null ? e.getFace() : net.minecraft.core.Direction.UP), p.level().getGameTime(), p.getUUID()));
            return;
        }
        Picking pick = PICKING.get(p.getUUID());
        if (pick == null || !s.is(ItemTags.SHOVELS)) return;
        PICKING.remove(p.getUUID());
        e.setCanceled(true);   // nao vira caminho de terra
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (p.level().getGameTime() > pick.until || !(((ServerLevel) p.level()).getEntity(pick.golem) instanceof SnowGolem g) || !g.isAlive()) return;
        BlockPos post = e.getPos().relative(e.getFace() != null ? e.getFace() : net.minecraft.core.Direction.UP);
        if (post.distSqr(g.blockPosition()) > 48 * 48) { p.displayClientMessage(Component.translatable("message.binoschristmas.golem.too_far"), true); return; }
        GolemData d = GolemData.of(g);
        d.mode = GolemData.SENTINEL;
        d.post = post.immutable();
        refresh(g);
        if (g.isPassenger()) g.stopRiding();
        GolemDuck.set(g, GolemDuck.SLEEPING, false);
        p.swing(e.getHand(), true);
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.sendParticles(ParticleTypes.SNOWFLAKE, post.getX() + 0.5, post.getY() + 0.2, post.getZ() + 0.5, 20, 0.4, 0.1, 0.4, 0.02);
        lvl.playSound(null, post, SoundEvents.SNOW_PLACE, SoundSource.PLAYERS, 1f, 1.2f);
        anim(g, ANIM_GREET);
        p.displayClientMessage(Component.translatable("message.binoschristmas.golem.sentinel_on"), true);
    }

    // ------------------------------------------------------------------ clique no golem

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void interact(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof SnowGolem g) || e.getHand() != InteractionHand.MAIN_HAND || GolemDuck.has(g, GolemDuck.EVIL)) return;
        Player p = e.getEntity();
        ItemStack s = e.getItemStack();
        if (s.is(Items.SHEARS)) return;   // tirar a abobora: o do jogo
        boolean client = p.level().isClientSide;
        Food food = Food.of(s);
        InteractionResult r = InteractionResult.PASS;
        if (food != null) r = client ? InteractionResult.SUCCESS : feed(g, p, s, food);
        else if (s.is(ItemTags.SHOVELS)) r = client ? InteractionResult.SUCCESS : shovel(g, p);
        else if (s.isEmpty()) r = client ? InteractionResult.SUCCESS : hand(g, p);
        if (r == InteractionResult.PASS) return;
        e.setCanceled(true);
        e.setCancellationResult(r);
    }

    private record Food(float heal, int chill, int cool, boolean extra) {
        static Food of(ItemStack s) {
            if (s.is(Items.SNOWBALL)) return new Food(1, 0, 10, false);
            if (s.is(Items.SNOW_BLOCK)) return new Food(4, 0, 20, false);
            if (s.is(Items.ICE)) return new Food(2, 0, 40, false);
            if (s.is(Items.PACKED_ICE)) return new Food(4, 2400, 100, true);    // 2 min sem derreter
            if (s.is(Items.BLUE_ICE)) return new Food(4, 6000, 100, true);      // 5 min sem derreter
            if (s.is(Items.PUMPKIN_PIE)) return new Food(4, 0, 0, false);
            if (s.is(Items.COOKIE)) return new Food(2, 0, 0, false);
            if (s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES) || s.is(Items.CARROT)) return new Food(1, 0, 0, false);
            return null;
        }
    }

    private static InteractionResult feed(SnowGolem g, Player p, ItemStack s, Food f) {
        GolemData d = GolemData.of(g);
        boolean hurt = g.getHealth() < g.getMaxHealth();
        if (!hurt && !(f.extra || f.cool > 0 && d.heat > 0)) {   // cheio e sem vantagem: recusa
            anim(g, ANIM_CURIOUS);
            p.displayClientMessage(Component.translatable("message.binoschristmas.golem.full"), true);
            return InteractionResult.CONSUME;
        }
        g.heal(f.heal);
        if (s.is(Items.PUMPKIN_PIE) && p instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Secrets.GOLEM_PIE);   // missao secreta
        d.heat = Math.max(0, d.heat - f.cool);
        if (f.chill > 0) d.chilledUntil = Math.max(d.chilledUntil, g.level().getGameTime() + f.chill);
        if (!p.getAbilities().instabuild) s.shrink(1);
        ServerLevel lvl = (ServerLevel) g.level();
        lvl.playSound(null, g.getX(), g.getY(), g.getZ(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.8f, 1.3f);
        lvl.playSound(null, g.getX(), g.getY(), g.getZ(), SoundEvents.SNOW_PLACE, SoundSource.NEUTRAL, 0.6f, 1.4f);
        lvl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, s.copyWithCount(1)), g.getX(), g.getY() + 1.5, g.getZ(), 8, 0.15, 0.1, 0.15, 0.05);
        lvl.sendParticles(ParticleTypes.HEART, g.getX(), g.getY() + 2.0, g.getZ(), 2, 0.25, 0.1, 0.25, 0);
        if (f.chill > 0) lvl.sendParticles(ParticleTypes.SNOWFLAKE, g.getX(), g.getY() + 1.0, g.getZ(), 20, 0.3, 0.5, 0.3, 0.02);
        wake(g);
        anim(g, ANIM_HAPPY);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult shovel(SnowGolem g, Player p) {
        GolemData d = GolemData.of(g);
        if (!d.ownedBy(p.getUUID())) { notYours(g, p, d); return InteractionResult.CONSUME; }
        if (d.mode == GolemData.SENTINEL) {   // ja e sentinela: volta a seguir
            d.mode = GolemData.FOLLOW;
            d.post = null;
            refresh(g);
            PICKING.remove(p.getUUID());
            anim(g, ANIM_HOP);
            p.displayClientMessage(Component.translatable("message.binoschristmas.golem.sentinel_off"), true);
            return InteractionResult.CONSUME;
        }
        Picking cur = PICKING.get(p.getUUID());
        if (cur != null && cur.golem.equals(g.getUUID())) {   // clicou de novo no golem: desiste
            PICKING.remove(p.getUUID());
            p.displayClientMessage(Component.translatable("message.binoschristmas.golem.pick_cancel"), true);
            return InteractionResult.CONSUME;
        }
        PICKING.put(p.getUUID(), new Picking(g.getUUID(), g.level().getGameTime() + 600));
        anim(g, ANIM_CURIOUS);
        p.displayClientMessage(Component.translatable("message.binoschristmas.golem.pick_post"), true);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult hand(SnowGolem g, Player p) {
        GolemData d = GolemData.of(g);
        if (!d.ownedBy(p.getUUID())) {
            anim(g, ANIM_CURIOUS);
            if (p.isSecondaryUseActive()) notYours(g, p, d);
            return InteractionResult.CONSUME;
        }
        if (GolemDuck.has(g, GolemDuck.SLEEPING)) { wake(g); return InteractionResult.CONSUME; }
        if (g.isPassenger()) {   // pedir para descer do treno
            g.stopRiding();
            anim(g, ANIM_HOP);
            return InteractionResult.CONSUME;
        }
        if (p.isSecondaryUseActive()) {   // agachado: seguir <-> ficar por aqui
            d.mode = d.mode == GolemData.FOLLOW ? GolemData.STAY : GolemData.FOLLOW;
            d.post = null;
            refresh(g);
            p.displayClientMessage(Component.translatable(d.mode == GolemData.FOLLOW ? "message.binoschristmas.golem.follow" : "message.binoschristmas.golem.stay"), true);
            anim(g, d.mode == GolemData.FOLLOW ? ANIM_HOP : ANIM_CURIOUS);
            return InteractionResult.CONSUME;
        }
        anim(g, ANIM_GREET);   // carinho
        return InteractionResult.CONSUME;
    }

    private static void notYours(SnowGolem g, Player p, GolemData d) {
        if (d.mode == GolemData.VILLAGE) p.displayClientMessage(Component.translatable("message.binoschristmas.golem.village"), true);
        else if (d.owner != null) {
            String name = UsernameCache.getLastKnownUsername(d.owner);
            p.displayClientMessage(Component.translatable("message.binoschristmas.golem.owned", name != null ? name : "?"), true);
        } else p.displayClientMessage(Component.translatable("message.binoschristmas.golem.wild"), true);
    }

    static void wake(SnowGolem g) {
        if (!GolemDuck.has(g, GolemDuck.SLEEPING)) return;
        GolemDuck.set(g, GolemDuck.SLEEPING, false);
        GolemData.of(g).wakeAt = g.level().getGameTime();
        anim(g, ANIM_WAKE);
    }

    // ------------------------------------------------------------------ dano: derretimento do jogo, acordar, reacao

    @SubscribeEvent
    public static void incoming(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof SnowGolem g) || g.level().isClientSide) return;
        // o derretimento do jogo (1 de dano por tick no deserto) vira o nosso, aos poucos
        if (e.getSource().is(DamageTypes.ON_FIRE) && !melting && !g.isOnFire()) { e.setCanceled(true); return; }
        if (e.getSource().getEntity() instanceof Player p && GolemData.of(g).ownedBy(p.getUUID()) && !p.isSecondaryUseActive()) {
            e.setCanceled(true);   // o dono nao machuca o proprio golem sem querer (agachado ainda pode)
            return;
        }
        wake(g);
    }

    @SubscribeEvent
    public static void damaged(LivingDamageEvent.Post e) {
        if (e.getEntity() instanceof SnowGolem g && !g.level().isClientSide && e.getNewDamage() > 0) anim(g, ANIM_HURT);
    }

    // bola de brincadeira acertou: festa, sem dano, sem gelo
    static void playHit(Snowball ball, Entity hit) {
        ServerLevel lvl = (ServerLevel) ball.level();
        lvl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.SNOWBALL)), ball.getX(), ball.getY(), ball.getZ(), 8, 0.1, 0.1, 0.1, 0.08);
        lvl.playSound(null, ball.getX(), ball.getY(), ball.getZ(), SoundEvents.SNOW_HIT, SoundSource.NEUTRAL, 0.7f, 1.3f);
        if (hit instanceof SnowGolem g) anim(g, ANIM_LAUGH);
    }

    // ------------------------------------------------------------------ tick (pesado so a cada segundo)

    @SubscribeEvent
    public static void tick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof SnowGolem g) || g.level().isClientSide || !g.isAlive()) return;
        if ((g.tickCount + g.getId()) % 20 != 0) return;
        if (GolemDuck.has(g, GolemDuck.EVIL)) { com.bino.binoschristmas.krampus.EvilSnowman.eachSecond(g); return; }
        GolemData d = GolemData.of(g);
        long now = g.level().getGameTime();
        heat(g, d, now);
        personality(g, d, now);
        if (d.mode == GolemData.SENTINEL && d.post != null) showPost(g, d);
    }

    // derretimento: o calor sobe aos poucos (bioma quente, Nether, fogo/lava/fogueira perto) e so depois machuca
    private static void heat(SnowGolem g, GolemData d, long now) {
        Level lvl = g.level();
        BlockPos pos = g.blockPosition();
        int gain = 0;
        if (lvl.getBiome(pos).is(BiomeTags.SNOW_GOLEM_MELTS) || lvl.dimensionType().ultraWarm()) gain += 6;
        gain += nearHeat(lvl, pos);
        boolean cold = lvl.getBiome(pos).value().coldEnoughToSnow(pos) || lvl.getBlockState(pos).is(BlockTags.SNOW) || lvl.getBlockState(pos.below()).is(BlockTags.SNOW);
        if (now < d.chilledUntil) gain = 0;   // comeu gelo compacto/azul
        if (gain > 0) d.heat = Math.min(100, d.heat + gain);
        else d.heat = Math.max(0, d.heat - (cold ? 12 : 4));
        if (d.heat <= 0) return;
        ServerLevel sl = (ServerLevel) lvl;
        int drops = 1 + d.heat / 25;
        sl.sendParticles(ParticleTypes.FALLING_WATER, g.getX(), g.getY() + 1.0, g.getZ(), drops, 0.3, 0.5, 0.3, 0);
        // 50+: 1 de dano a cada 3 s; 85+: a cada 2 s. Nunca mais que isso.
        int every = d.heat >= 85 ? 40 : d.heat >= 50 ? 60 : 0;
        if (every > 0 && (now / 20) % (every / 20) == 0) {
            melting = true;
            try { g.hurt(g.damageSources().onFire(), 1.0f); } finally { melting = false; }
            anim(g, ANIM_SHIVER);
        }
    }

    private static int nearHeat(Level lvl, BlockPos c) {
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-2, -1, -2), c.offset(2, 2, 2))) {
            BlockState s = lvl.getBlockState(p);
            if (s.is(BlockTags.FIRE) || s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK)
                    || s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT)) return 10;
        }
        return 0;
    }

    // jeitinho: cumprimenta o dono quando ele chega, e de vez em quando faz alguma coisinha sozinho
    private static void personality(SnowGolem g, GolemData d, long now) {
        if (!GolemGoals.idle(g)) return;
        Player o = GolemGoals.owner(g);
        if (o != null) {
            double dd = o.distanceToSqr(g);
            if (dd > 14 * 14) d.ownerWasFar = true;
            else if (dd < 5 * 5 && d.ownerWasFar && now >= d.nextGreet) {
                d.ownerWasFar = false;
                d.nextGreet = now + 1200;
                g.getLookControl().setLookAt(o, 30f, 30f);
                anim(g, ANIM_GREET);
                return;
            }
        }
        if (now < d.nextIdle) return;
        d.nextIdle = now + 600 + g.getRandom().nextInt(1200);   // 30 s a 1,5 min
        anim(g, g.getRandom().nextBoolean() ? ANIM_CURIOUS : ANIM_HOP);
    }

    // o dono segurando uma pa ve o posto marcado
    private static void showPost(SnowGolem g, GolemData d) {
        if (!(GolemGoals.owner(g) instanceof ServerPlayer o) || !o.getMainHandItem().is(ItemTags.SHOVELS) || o.distanceToSqr(g) > 32 * 32) return;
        ((ServerLevel) g.level()).sendParticles(o, ParticleTypes.SNOWFLAKE, false,
                d.post.getX() + 0.5, d.post.getY() + 0.1, d.post.getZ() + 0.5, 6, 0.35, 0.05, 0.35, 0.0);
    }

    // ------------------------------------------------------------------ treno: os golens que seguem o dono sobem junto

    @SubscribeEvent
    public static void mount(EntityMountEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntityMounting() instanceof ServerPlayer p) || !(e.getEntityBeingMounted() instanceof SleighEntity sleigh)) return;
        // depois do jogador sentar (no fim do tick), para nao mexer nos passageiros no meio da subida
        boolean mounting = e.isMounting();
        p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount() + 1, () -> {
            if (mounting) {
                if (p.getVehicle() != sleigh) return;
                for (SnowGolem g : sleigh.level().getEntitiesOfClass(SnowGolem.class, sleigh.getBoundingBox().inflate(12),
                        g -> GolemData.of(g).ownedBy(p.getUUID()) && GolemData.of(g).mode == GolemData.FOLLOW && GolemGoals.canAct(g))) {
                    if (!g.startRiding(sleigh, false)) break;   // treno cheio
                    g.setTarget(null);
                    g.getNavigation().stop();
                }
            } else {
                for (Entity x : sleigh.getPassengers().toArray(Entity[]::new))
                    if (x instanceof SnowGolem g && GolemData.of(g).ownedBy(p.getUUID())) g.stopRiding();
            }
        }));
    }
}
