package com.bino.binoschristmas.golem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

// IA do Golem de Neve. Os objetivos do jogo sao trocados por estes quando o golem entra no mundo
// (os objetivos nao ficam salvos, entao isso acontece toda vez que ele carrega).
//   prioridade baixa = mais importante. Mexer e olhar (MOVE/LOOK) sao disputados: o mais importante vence.
public final class GolemGoals {
    private GolemGoals() {}

    public static final String PLAY_TAG = "binoschristmas.play";

    public static void install(SnowGolem g) {
        g.goalSelector.removeAllGoals(x -> true);
        g.targetSelector.removeAllGoals(x -> true);
        g.goalSelector.addGoal(1, new Ranged(g));
        g.goalSelector.addGoal(2, new Post(g));
        g.goalSelector.addGoal(3, new FollowOwner(g));
        g.goalSelector.addGoal(4, new Sleep(g));
        g.goalSelector.addGoal(5, new Play(g));
        g.goalSelector.addGoal(5, new Kids(g));
        g.goalSelector.addGoal(6, new BuildSnow(g));
        g.goalSelector.addGoal(7, new Stroll(g));
        g.goalSelector.addGoal(8, new LookAtPlayerGoal(g, Player.class, 6.0f));
        g.goalSelector.addGoal(9, new RandomLookAroundGoal(g));
        g.targetSelector.addGoal(1, new Guard(g));
    }

    // ------------------------------------------------------------------ utilidades

    /** acordado, fora do treno e sem estar congelado */
    public static boolean canAct(SnowGolem g) {
        return !GolemDuck.has(g, GolemDuck.SLEEPING) && !g.isPassenger() && !Freeze.isFrozen(g);
    }

    static boolean idle(SnowGolem g) { return canAct(g) && g.getTarget() == null; }

    @Nullable
    public static Player owner(SnowGolem g) {
        GolemData d = GolemData.of(g);
        if (d.owner == null) return null;
        Player p = g.level().getPlayerByUUID(d.owner);
        return p != null && p.isAlive() && !p.isSpectator() ? p : null;
    }

    /** o ponto que o golem cuida: o dono (seguindo), o posto (sentinela), a vila ou ele mesmo */
    static Vec3 anchor(SnowGolem g) {
        GolemData d = GolemData.of(g);
        if (d.mode == GolemData.SENTINEL && d.post != null) return Vec3.atBottomCenterOf(d.post);
        if (d.mode == GolemData.VILLAGE && d.village != null) return Vec3.atBottomCenterOf(d.village);
        Player o = d.mode == GolemData.FOLLOW ? owner(g) : null;
        if (o != null && o.distanceToSqr(g) < 24 * 24) return o.position();
        return g.position();
    }

    static double guardRadius(SnowGolem g) {
        return switch (GolemData.of(g).mode) { case GolemData.SENTINEL -> 14; case GolemData.VILLAGE -> 22; default -> 11; };
    }

    static boolean dangerNear(LivingEntity e, double r) {
        return !e.level().getEntitiesOfClass(Mob.class, e.getBoundingBox().inflate(r), m -> m instanceof Enemy && m.isAlive()).isEmpty();
    }

    /** bola de neve de brincadeira (nao gela, nao empurra: so faz a festa ao bater) */
    static void throwPlay(SnowGolem from, LivingEntity to) {
        Release.later(from, () -> { if (to.isAlive()) shootPlay(from, to); });
    }

    private static void shootPlay(SnowGolem from, LivingEntity to) {
        Snowball ball = new Snowball(from.level(), from);
        ball.addTag(PLAY_TAG);
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        double dy = to.getEyeY() - 1.1 - ball.getY();
        ball.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 1.2f, 6f);
        from.playSound(SoundEvents.SNOW_GOLEM_SHOOT, 0.8f, 1.2f + from.getRandom().nextFloat() * 0.3f);
        from.level().addFreshEntity(ball);
    }

    // ------------------------------------------------------------------ ataque (o do jogo, com travas)

    static final class Ranged extends RangedAttackGoal {
        private final SnowGolem g;
        Ranged(SnowGolem g) { super(g, 1.25, 20, 10.0f); this.g = g; }
        @Override public boolean canUse() { return canAct(g) && super.canUse(); }
        @Override public boolean canContinueToUse() { return canAct(g) && super.canContinueToUse(); }
    }

    // ------------------------------------------------------------------ alvo: protege o dono, o posto ou a vila

    static final class Guard extends Goal {
        private final SnowGolem g;
        private LivingEntity found;
        Guard(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.TARGET)); }

        @Override
        public boolean canUse() {
            if ((g.tickCount + g.getId()) % 10 != 0 || !canAct(g)) return false;
            found = pick();
            return found != null;
        }

        @Nullable
        private LivingEntity pick() {
            GolemData d = GolemData.of(g);
            int now = g.tickCount;
            // 1) quem bateu no golem (menos o dono, outros golens e aldeoes)
            LivingEntity hurtBy = g.getLastHurtByMob();
            if (valid(hurtBy) && now - g.getLastHurtByMobTimestamp() < 100) return hurtBy;
            Player o = owner(g);
            if (o != null && d.mode != GolemData.VILLAGE && o.distanceToSqr(g) < 20 * 20) {
                // 2) quem esta atacando o dono (pode ser jogador: so se estiver agredindo o dono)
                LivingEntity atk = o.getLastHurtByMob();
                if (valid(atk) && o.tickCount - o.getLastHurtByMobTimestamp() < 100 && atk.distanceToSqr(g) < 18 * 18) return atk;
                // 3) o monstro que o dono esta atacando
                LivingEntity hit = o.getLastHurtMob();
                if (hit instanceof Enemy && valid(hit) && o.tickCount - o.getLastHurtMobTimestamp() < 100 && hit.distanceToSqr(g) < 16 * 16) return hit;
            }
            Vec3 a = anchor(g);
            double r = guardRadius(g);
            // 4) vila: quem machucou um aldeao
            if (d.mode == GolemData.VILLAGE) {
                for (Villager v : g.level().getEntitiesOfClass(Villager.class, g.getBoundingBox().inflate(r))) {
                    LivingEntity atk = v.getLastHurtByMob();
                    if (valid(atk) && v.tickCount - v.getLastHurtByMobTimestamp() < 120) return atk;
                }
            }
            // 5) monstros perto do ponto que ele cuida (jogadores nunca entram aqui)
            LivingEntity best = null; double bd = Double.MAX_VALUE;
            for (Mob m : g.level().getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(a, a).inflate(r, 6, r),
                    m -> m instanceof Enemy && valid(m))) {
                if (m.distanceToSqr(g) > 18 * 18 || !g.getSensing().hasLineOfSight(m)) continue;
                double dd = m.distanceToSqr(a);
                if (dd < bd) { bd = dd; best = m; }
            }
            return best;
        }

        private boolean valid(@Nullable LivingEntity t) {
            if (t == null || !t.isAlive() || t == g || t instanceof SnowGolem) return false;
            if (t instanceof Villager || t instanceof net.minecraft.world.entity.animal.IronGolem) return false;
            GolemData d = GolemData.of(g);
            if (t instanceof Player p) return !p.isCreative() && !p.isSpectator() && !d.ownedBy(p.getUUID());
            return true;
        }

        @Override public void start() { g.setTarget(found); }

        @Override
        public boolean canContinueToUse() {
            LivingEntity t = g.getTarget();
            if (t == null || !t.isAlive() || !canAct(g) || t.distanceToSqr(g) > 22 * 22) return false;
            if (t instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
            GolemData d = GolemData.of(g);
            // sentinela/vila: persegue um pouco, mas nao se afasta demais do lugar
            if ((d.mode == GolemData.SENTINEL || d.mode == GolemData.VILLAGE) && t.distanceToSqr(anchor(g)) > Math.pow(guardRadius(g) + 6, 2)) return false;
            return true;
        }

        @Override public void stop() { g.setTarget(null); }
    }

    // ------------------------------------------------------------------ sentinela / vila: volta para o lugar

    static final class Post extends Goal {
        private final SnowGolem g;
        Post(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.MOVE)); }

        private double leash() { return GolemData.of(g).mode == GolemData.SENTINEL ? 2.5 : 16; }

        private boolean guarding() {
            int m = GolemData.of(g).mode;
            return m == GolemData.SENTINEL && GolemData.of(g).post != null || m == GolemData.VILLAGE && GolemData.of(g).village != null;
        }

        @Override
        public boolean canUse() {
            return guarding() && idle(g) && g.position().distanceToSqr(anchor(g)) > leash() * leash();
        }
        @Override public boolean canContinueToUse() { return guarding() && idle(g) && !g.getNavigation().isDone(); }
        @Override public void start() { Vec3 a = anchor(g); g.getNavigation().moveTo(a.x, a.y, a.z, 1.0); }
        @Override public void stop() { g.getNavigation().stop(); }
    }

    // ------------------------------------------------------------------ segue o dono

    static final class FollowOwner extends Goal {
        private final SnowGolem g;
        private Player o;
        private int repath;
        FollowOwner(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            if (GolemData.of(g).mode != GolemData.FOLLOW || g.getTarget() != null || g.isPassenger() || Freeze.isFrozen(g)) return false;
            o = owner(g);
            return o != null && !o.isPassenger() && o.level() == g.level() && g.distanceToSqr(o) > 7 * 7;
        }
        @Override
        public boolean canContinueToUse() {
            return o != null && o.isAlive() && g.getTarget() == null && !Freeze.isFrozen(g) && !g.isPassenger()
                    && GolemData.of(g).mode == GolemData.FOLLOW && g.distanceToSqr(o) > 3 * 3;
        }
        @Override public void start() { repath = 0; GolemDuck.set(g, GolemDuck.SLEEPING, false); }
        @Override public void stop() { g.getNavigation().stop(); o = null; }

        @Override
        public void tick() {
            g.getLookControl().setLookAt(o, 10f, g.getMaxHeadXRot());
            if (--repath > 0) return;
            repath = adjustedTickDelay(10);
            if (g.distanceToSqr(o) > 20 * 20 && teleport()) return;
            g.getNavigation().moveTo(o, 1.1);
        }

        // muito longe: aparece perto do dono (como os lobos)
        private boolean teleport() {
            BlockPos b = o.blockPosition();
            for (int i = 0; i < 10; i++) {
                BlockPos p = b.offset(g.getRandom().nextInt(7) - 3, g.getRandom().nextInt(3) - 1, g.getRandom().nextInt(7) - 3);
                if (Math.abs(p.getX() - b.getX()) < 2 && Math.abs(p.getZ() - b.getZ()) < 2) continue;
                if (!g.level().getBlockState(p.below()).isFaceSturdy(g.level(), p.below(), Direction.UP)) continue;
                if (!g.level().noCollision(g, g.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(g.position())))) continue;
                g.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, g.getYRot(), g.getXRot());
                g.getNavigation().stop();
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ dormir a noite

    static final class Sleep extends Goal {
        private final SnowGolem g;
        Sleep(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }

        private boolean calm() {
            if (!g.level().isNight() || g.isPassenger() || g.getTarget() != null || Freeze.isFrozen(g)) return false;
            GolemData d = GolemData.of(g);
            if (g.level().getGameTime() - d.wakeAt < 1200) return false;   // acabou de ser acordado
            if (d.mode == GolemData.FOLLOW) {   // so dorme se o dono estiver parado por perto (ou longe de vez)
                Player o = owner(g);
                if (o != null && o.distanceToSqr(g) < 40 * 40 && (o.distanceToSqr(g) > 10 * 10 || o.getDeltaMovement().horizontalDistanceSqr() > 0.002)) return false;
            }
            return !dangerNear(g, 12);
        }

        @Override
        public boolean canUse() {
            return (g.tickCount + g.getId()) % 40 == 0 && g.getRandom().nextInt(6) == 0 && calm();
        }

        @Override
        public boolean canContinueToUse() {
            if ((g.tickCount + g.getId()) % 10 != 0) return GolemDuck.has(g, GolemDuck.SLEEPING);
            return GolemDuck.has(g, GolemDuck.SLEEPING) && calm();
        }

        @Override public void start() { g.getNavigation().stop(); GolemDuck.set(g, GolemDuck.SLEEPING, true); }

        @Override
        public void stop() {
            if (GolemDuck.has(g, GolemDuck.SLEEPING)) { GolemDuck.set(g, GolemDuck.SLEEPING, false); GolemEvents.anim(g, GolemEvents.ANIM_WAKE); }
            GolemData.of(g).wakeAt = g.level().getGameTime();
        }

        @Override public boolean requiresUpdateEveryTick() { return false; }
    }

    // ------------------------------------------------------------------ brincar com outro golem (troca de bolas de neve)

    static final class Play extends Goal {
        private final SnowGolem g;
        private SnowGolem friend;
        private int time, turn;
        Play(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            if ((g.tickCount + g.getId()) % 40 != 0 || !idle(g)) return false;
            GolemData d = GolemData.of(g);
            long now = g.level().getGameTime();
            if (now < d.nextPlay || d.mode == GolemData.SENTINEL) return false;
            d.nextPlay = now + 400 + g.getRandom().nextInt(800);
            if (g.getRandom().nextInt(3) != 0 || dangerNear(g, 14)) return false;
            for (SnowGolem o : g.level().getEntitiesOfClass(SnowGolem.class, g.getBoundingBox().inflate(12), o -> o != g && idle(o))) {
                friend = o;
                GolemData.of(o).nextPlay = now + 600;   // o amigo nao comeca outra brincadeira junto
                return true;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return time > 0 && friend != null && friend.isAlive() && idle(g) && idle(friend) && g.distanceToSqr(friend) < 16 * 16;
        }

        @Override public void start() { time = 160 + g.getRandom().nextInt(160); turn = 20; GolemEvents.anim(g, GolemEvents.ANIM_HOP); }
        @Override public void stop() { g.getNavigation().stop(); friend = null; }

        @Override
        public void tick() {
            time--;
            g.getLookControl().setLookAt(friend, 30f, 30f);
            friend.getLookControl().setLookAt(g, 30f, 30f);
            double d = g.distanceTo(friend);
            if (d > 6) { if (g.tickCount % 10 == 0) g.getNavigation().moveTo(friend, 1.0); return; }
            if (d < 3 && g.tickCount % 10 == 0) {   // um passinho para tras: espaco para jogar
                Vec3 away = g.position().add(g.position().subtract(friend.position()).normalize().scale(3));
                g.getNavigation().moveTo(away.x, away.y, away.z, 1.0);
                return;
            }
            g.getNavigation().stop();
            if (--turn > 0) return;
            turn = 25 + g.getRandom().nextInt(20);
            boolean mine = g.getRandom().nextBoolean();
            if (mine) throwPlay(g, friend); else throwPlay(friend, g);
        }
    }

    // ------------------------------------------------------------------ criancas da vila

    static final class Kids extends Goal {
        private final SnowGolem g;
        private Villager kid;
        private int time, beat;
        Kids(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        private static boolean scared(Villager v) {
            var b = v.getBrain();
            return b.hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE) || b.hasMemoryValue(MemoryModuleType.HURT_BY)
                    || b.isActive(net.minecraft.world.entity.schedule.Activity.PANIC) || v.isSleeping();
        }

        @Override
        public boolean canUse() {
            if ((g.tickCount + g.getId()) % 40 != 20 || !idle(g)) return false;
            GolemData d = GolemData.of(g);
            long now = g.level().getGameTime();
            if (now < d.nextPlay) return false;
            d.nextPlay = now + 500 + g.getRandom().nextInt(700);
            if (g.getRandom().nextInt(2) != 0 || dangerNear(g, 14)) return false;
            List<Villager> kids = g.level().getEntitiesOfClass(Villager.class, g.getBoundingBox().inflate(10), v -> v.isBaby() && !scared(v));
            if (kids.isEmpty()) return false;
            kid = kids.get(g.getRandom().nextInt(kids.size()));
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return time > 0 && kid != null && kid.isAlive() && kid.isBaby() && !scared(kid) && idle(g) && g.distanceToSqr(kid) < 14 * 14;
        }

        @Override public void start() { time = 200 + g.getRandom().nextInt(120); beat = 10; GolemEvents.anim(g, GolemEvents.ANIM_GREET); }
        @Override public void stop() { g.getNavigation().stop(); kid = null; }

        @Override
        public void tick() {
            time--;
            g.getLookControl().setLookAt(kid, 30f, 30f);
            var brain = kid.getBrain();
            brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(g, true));
            if (g.tickCount % 20 == 0 && kid.distanceToSqr(g) > 2.5 * 2.5)   // a crianca vem correndo ver o golem
                brain.setMemoryWithExpiry(MemoryModuleType.WALK_TARGET, new WalkTarget(g, 0.6f, 2), 40);
            if (g.distanceToSqr(kid) > 5 * 5) { if (g.tickCount % 20 == 0) g.getNavigation().moveTo(kid, 0.8); return; }
            g.getNavigation().stop();
            if (--beat > 0) return;
            beat = 30 + g.getRandom().nextInt(30);
            switch (g.getRandom().nextInt(3)) {
                case 0 -> throwPlay(g, kid);                       // bolinha de brincadeira (nao gela)
                case 1 -> GolemEvents.anim(g, GolemEvents.ANIM_HOP);
                default -> GolemEvents.anim(g, GolemEvents.ANIM_GREET);
            }
            if (kid.onGround()) kid.getJumpControl().jump();   // pulinho de alegria
            ((ServerLevel) g.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                    kid.getX(), kid.getY() + kid.getBbHeight() + 0.2, kid.getZ(), 2, 0.2, 0.1, 0.2, 0);
        }
    }

    // ------------------------------------------------------------------ constroi montinhos de neve

    static final class BuildSnow extends Goal {
        private final SnowGolem g;
        private final List<BlockPos> plan = new ArrayList<>();
        private final List<Integer> layers = new ArrayList<>();
        private int step, time;
        BuildSnow(SnowGolem g) { this.g = g; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            if ((g.tickCount + g.getId()) % 100 != 50 || !idle(g)) return false;
            GolemData d = GolemData.of(g);
            long now = g.level().getGameTime();
            if (now < d.nextBuild) return false;
            d.nextBuild = now + 6000 + g.getRandom().nextInt(6000);   // de 5 a 10 minutos entre uma obra e outra
            if (!(g.level() instanceof ServerLevel sl) || !EventHooks.canEntityGrief(sl, g)) return false;
            if (d.mode == GolemData.SENTINEL || dangerNear(g, 14)) return false;
            BlockPos here = g.blockPosition();
            if (!g.level().getBiome(here).value().coldEnoughToSnow(here) && !g.level().getBlockState(here).is(Blocks.SNOW)) return false;
            return plan();
        }

        // escolhe um lugar aberto, ao ar livre, com chao natural, sem nada construido por perto e sem neve demais
        private boolean plan() {
            Level lvl = g.level();
            for (int tries = 0; tries < 8; tries++) {
                int x = g.getBlockX() + g.getRandom().nextInt(13) - 6, z = g.getBlockZ() + g.getRandom().nextInt(13) - 6;
                BlockPos top = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
                if (Math.abs(top.getY() - g.getBlockY()) > 2 || !lvl.canSeeSky(top) || !natural(top) || crowded(top)) continue;
                plan.clear(); layers.clear();
                switch (g.getRandom().nextInt(3)) {
                    case 0 -> {   // montinho: alto no meio, baixo em volta
                        add(top, 4);
                        for (Direction dir : Direction.Plane.HORIZONTAL) add(top.relative(dir), 2);
                    }
                    case 1 -> {   // pilha: um bloco de neve com um chapeu de neve
                        add(top, 8);
                        add(top.above(), 3);
                    }
                    default -> {  // murinho de 3
                        Direction dir = Direction.Plane.HORIZONTAL.getRandomDirection(g.getRandom());
                        add(top.relative(dir.getOpposite()), 3); add(top, 4); add(top.relative(dir), 3);
                    }
                }
                if (!plan.isEmpty()) return true;
            }
            return false;
        }

        private void add(BlockPos p, int n) {
            BlockPos q = g.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            if (plan.contains(p)) q = p;   // a pilha: o chapeu vai em cima do bloco de neve que ainda nao existe
            else if (Math.abs(q.getY() - p.getY()) > 1 || !natural(q)) return;
            plan.add(q); layers.add(n);
        }

        // chao natural: terra, grama, neve, pedra, areia, gelo (nada de tabua, vidro, etc.)
        private boolean natural(BlockPos p) {
            Level lvl = g.level();
            BlockState at = lvl.getBlockState(p), below = lvl.getBlockState(p.below());
            if (!(at.isAir() || at.is(Blocks.SNOW) || at.canBeReplaced() && at.getFluidState().isEmpty())) return false;
            if (!(below.is(BlockTags.DIRT) || below.is(Blocks.SNOW_BLOCK) || below.is(BlockTags.BASE_STONE_OVERWORLD)
                    || below.is(BlockTags.SAND) || below.is(BlockTags.ICE) || below.is(Blocks.GRAVEL))) return false;
            return below.isFaceSturdy(lvl, p.below(), Direction.UP);
        }

        // perto de coisas de jogador (qualquer bloco que nao seja natural) ou com neve demais: nao constroi
        private boolean crowded(BlockPos c) {
            Level lvl = g.level();
            int snow = 0;
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-3, -1, -3), c.offset(3, 2, 3))) {
                BlockState s = lvl.getBlockState(p);
                if (s.isAir()) continue;
                if (s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SNOW) && s.getValue(SnowLayerBlock.LAYERS) >= 3) { if (++snow > 5) return true; continue; }
                if (s.is(BlockTags.DIRT) || s.is(BlockTags.SNOW) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                        || s.is(BlockTags.ICE) || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS) || s.is(Blocks.GRAVEL)
                        || s.canBeReplaced()) continue;
                if (s.is(BlockTags.LOGS) && lvl.canSeeSky(p.above())) continue;   // tronco de arvore
                return true;
            }
            return lvl.getBlockEntity(c) != null;
        }

        @Override public void start() { step = 0; time = 400; }
        @Override public boolean canContinueToUse() { return step < plan.size() && time > 0 && idle(g) && !dangerNear(g, 10); }
        @Override public void stop() { g.getNavigation().stop(); plan.clear(); }

        @Override
        public void tick() {
            time--;
            BlockPos p = plan.get(step);
            g.getLookControl().setLookAt(p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5);
            if (g.distanceToSqr(Vec3.atBottomCenterOf(p)) > 2.5 * 2.5) {
                if (g.tickCount % 15 == 0) g.getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0.9);
                return;
            }
            g.getNavigation().stop();
            if (g.tickCount % 12 != 0) return;
            place(p, layers.get(step));
            step++;
        }

        private void place(BlockPos p, int n) {
            Level lvl = g.level();
            BlockState cur = lvl.getBlockState(p);
            BlockState put;
            if (n >= 8) put = Blocks.SNOW_BLOCK.defaultBlockState();
            else {
                int have = cur.is(Blocks.SNOW) ? cur.getValue(SnowLayerBlock.LAYERS) : 0;
                if (have >= n) return;
                put = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, n);
            }
            if (!(cur.isAir() || cur.is(Blocks.SNOW) || cur.canBeReplaced() && cur.getFluidState().isEmpty())) return;
            if (!put.canSurvive(lvl, p)) return;
            lvl.setBlockAndUpdate(p, put);
            lvl.playSound(null, p, SoundEvents.SNOW_PLACE, SoundSource.NEUTRAL, 0.8f, 0.9f + g.getRandom().nextFloat() * 0.2f);
            ((ServerLevel) lvl).sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, put),
                    p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5, 8, 0.25, 0.15, 0.25, 0.05);
            GolemEvents.anim(g, GolemEvents.ANIM_BUILD);
        }
    }

    // ------------------------------------------------------------------ passear (o do jogo, mas a sentinela fica no posto)

    static final class Stroll extends WaterAvoidingRandomStrollGoal {
        private final SnowGolem g;
        Stroll(SnowGolem g) { super(g, 1.0, 1.0000001E-5f); this.g = g; }
        @Override
        public boolean canUse() {
            return canAct(g) && GolemData.of(g).mode != GolemData.SENTINEL && super.canUse();
        }
        @Override
        public boolean canContinueToUse() { return canAct(g) && super.canContinueToUse(); }
    }

    static float wrap(float a) { return Mth.wrapDegrees(a); }
}
