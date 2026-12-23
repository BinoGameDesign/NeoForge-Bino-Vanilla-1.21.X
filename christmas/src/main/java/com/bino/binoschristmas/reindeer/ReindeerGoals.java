package com.bino.binoschristmas.reindeer;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

// IA das renas. Cada comportamento e um Goal; o numero da prioridade fica em ReindeerEntity.registerGoals.
// Regra geral: os goals do dia a dia so rodam com a rena "livre" (sem susto, sem estar atrelada, sem estar ocupada).
// Para nao ficarem todas iguais, quase tudo tem sorteio e depende da personalidade (coragem/curiosidade).
final class ReindeerGoals {
    private ReindeerGoals() {}

    static final EnumSet<Goal.Flag> MOVE_LOOK = EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK);

    // ------------------------------------------------------------------ fuga (correndo, para longe do perigo)
    static final class Panic extends Goal {
        final ReindeerEntity r;
        Panic(ReindeerEntity r) { this.r = r; setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() { return r.panicTicks > 0 && !r.isPassenger(); }
        @Override public boolean canContinueToUse() { return canUse(); }
        @Override public void start() { r.setState(ReindeerEntity.IDLE); run(); }
        @Override public void tick() { if (r.getNavigation().isDone() || r.tickCount % 30 == 0) run(); }
        private void run() {
            Vec3 from = r.panicFrom != null ? r.panicFrom : r.position();
            Vec3 to = DefaultRandomPos.getPosAway(r, 16, 7, from);
            if (to == null) to = LandRandomPos.getPos(r, 10, 5);
            double speed = r.isBaby() ? 1.6 : 2.0 + r.bravery() * 0.1;
            if (to != null) r.runTo(to.x, to.y, to.z, speed);
        }
        @Override public void stop() { r.getNavigation().stop(); }
    }

    // ------------------------------------------------------------------ ocupada (chacoalhando, carinho, briga, cena do Rudolph)
    static final class Busy extends Goal {
        final ReindeerEntity r;
        Busy(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() { return (r.busyTicks > 0 || r.discoveryTicks > 0) && r.panicTicks <= 0 && !r.isPassenger(); }
        @Override public void start() { r.getNavigation().stop(); }
        @Override public void tick() {
            if (r.busyWith != null) r.getLookControl().setLookAt(r.busyWith, 30, 30);
            else if (r.discoveryTicks > 0) {
                Player p = r.level().getNearestPlayer(r, 30);
                if (p != null) r.getLookControl().setLookAt(p, 30, 30);
            }
        }
    }

    // ------------------------------------------------------------------ alerta: para, levanta a cabeca e encara
    static final class Alert extends Goal {
        final ReindeerEntity r;
        Alert(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() { return r.alertTicks > 0 && r.panicTicks <= 0 && !r.isPassenger(); }
        @Override public void start() {
            r.getNavigation().stop(); r.setState(ReindeerEntity.ALERT);
            if (r.getRandom().nextInt(3) == 0) r.playSound(ChristmasRegistry.REINDEER_SNORT.get(), 0.9f, r.getVoicePitch());
        }
        @Override public void tick() {
            if (r.threat != null && r.threat.isAlive()) r.getLookControl().setLookAt(r.threat, 20, 20);
            else if (r.threatPos != null) r.getLookControl().setLookAt(r.threatPos.x, r.threatPos.y + 1.5, r.threatPos.z);
        }
        @Override public void stop() { if (r.state() == ReindeerEntity.ALERT) r.setState(ReindeerEntity.IDLE); }
    }

    // ------------------------------------------------------------------ chacoalhar a agua depois de nadar
    static final class Shake extends Goal {
        final ReindeerEntity r;
        Shake(ReindeerEntity r) { this.r = r; setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() { return r.state() == ReindeerEntity.SHAKE; }
        @Override public void start() { r.getNavigation().stop(); r.playSound(SoundEvents.WOLF_SHAKE, 0.6f, 0.8f); }
    }

    // ------------------------------------------------------------------ cenoura na mao: selvagem so vem se voce estiver agachado
    static final class Tempt extends TemptGoal {
        final ReindeerEntity r;
        Tempt(ReindeerEntity r) { super(r, 1.05, s -> s.is(Items.CARROT) || s.is(Items.GOLDEN_CARROT), false); this.r = r; }
        @Override public boolean canUse() {
            if (!r.free() || !super.canUse()) return false;
            return player != null && (r.familiarWith(player) || player.isShiftKeyDown() || com.bino.binoschristmas.hat.SantaHatItem.wearing(player));
        }
    }

    // ------------------------------------------------------------------ domesticada: acompanha o dono
    static final class FollowOwner extends Goal {
        final ReindeerEntity r;
        Player owner;
        FollowOwner(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() {
            if (!r.isTamed() || !r.follows() || !r.free()) return false;
            owner = r.ownerPlayer();
            return owner != null && !owner.isSpectator() && r.distanceToSqr(owner) > 7 * 7;
        }
        @Override public boolean canContinueToUse() { return owner != null && owner.isAlive() && r.free() && r.distanceToSqr(owner) > 3.5 * 3.5; }
        @Override public void start() { r.setState(ReindeerEntity.IDLE); }
        @Override public void tick() {
            r.getLookControl().setLookAt(owner, 10, r.getMaxHeadXRot());
            if (r.tickCount % 10 == 0) r.getNavigation().moveTo(owner, r.distanceToSqr(owner) > 16 * 16 ? 1.9 : 1.25);
        }
        @Override public void stop() { r.getNavigation().stop(); owner = null; }
    }

    // ------------------------------------------------------------------ filhote fica perto da mae
    static final class FollowMother extends Goal {
        final ReindeerEntity r;
        ReindeerEntity mom;
        FollowMother(ReindeerEntity r) { this.r = r; setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() {
            if (!r.isBaby() || r.motherId == null || !r.free() || !(r.level() instanceof ServerLevel sl)) return false;
            mom = sl.getEntity(r.motherId) instanceof ReindeerEntity m && m.isAlive() ? m : null;
            return mom != null && r.distanceToSqr(mom) > 4 * 4;
        }
        @Override public boolean canContinueToUse() { return mom != null && mom.isAlive() && r.free() && r.distanceToSqr(mom) > 2 * 2; }
        @Override public void tick() {
            if (r.tickCount % 8 == 0) r.getNavigation().moveTo(mom, r.distanceToSqr(mom) > 10 * 10 ? 1.7 : 1.2);
        }
        @Override public void stop() { mom = null; }
    }

    // ------------------------------------------------------------------ migracao: a lider leva a manada ate um bioma frio
    static final class Migrate extends Goal {
        final ReindeerEntity r;
        Migrate(ReindeerEntity r) { this.r = r; setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() {
            if (!r.migrating || !r.free() || r.hungry() || r.isBaby() || r.isTamed()) return false;
            if (r.tickCount % 20 != 0 || !r.isLeader()) return false;
            if (arrived()) return false;
            if (r.migrateTarget == null && !r.migrateSearched) search();
            return r.migrateTarget != null;
        }
        private boolean arrived() {
            if (!ReindeerEntity.coldBiome(r.level().getBiome(r.blockPosition()))) return false;
            // chegou: a manada para de migrar e passa a viver aqui
            r.migrating = false;
            for (ReindeerEntity o : r.herd(40)) o.migrating = false;
            return true;
        }
        private void search() {
            r.migrateSearched = true;
            if (!(r.level() instanceof ServerLevel sl)) return;
            var found = sl.findClosestBiome3d(ReindeerEntity::coldBiome, r.blockPosition(), 1600, 64, 64);
            if (found == null) { r.migrating = false; return; }
            r.migrateTarget = found.getFirst();
            for (ReindeerEntity o : r.herd(40)) { o.migrateTarget = r.migrateTarget; o.migrateSearched = true; }
        }
        @Override public void start() {
            // caminha ate 14 blocos na direcao do destino (a manada vem atras no Herd)
            Vec3 dir = Vec3.atCenterOf(r.migrateTarget).subtract(r.position()).multiply(1, 0, 1);
            if (dir.lengthSqr() < 4) { r.migrating = false; return; }
            dir = dir.normalize().scale(10 + r.getRandom().nextInt(5));
            int x = Mth.floor(r.getX() + dir.x), z = Mth.floor(r.getZ() + dir.z);
            int y = r.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            r.runTo(x + 0.5, y, z + 0.5, 0.95);
        }
        @Override public boolean canContinueToUse() { return r.free() && !r.getNavigation().isDone(); }
    }

    // ------------------------------------------------------------------ manada: ficar perto do grupo (ou da lider)
    static final class Herd extends Goal {
        final ReindeerEntity r;
        Vec3 goal;
        Herd(ReindeerEntity r) { this.r = r; setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() {
            if (!r.free() || r.isTamed() && r.follows() || r.state() == ReindeerEntity.REST) return false;
            if (r.getRandom().nextInt(r.calmCooldown > 0 ? 5 : 20) != 0) return false;   // depois de um susto procura o grupo logo
            boolean night = r.level().isNight();
            double radius = (night ? 5 : 9) + r.curiosity() * 3;
            ReindeerEntity lead = r.leader();
            if (lead != r && (r.migrating || lead.isRudolph())) {   // seguindo a lider
                if (r.distanceToSqr(lead) < (radius * 0.7) * (radius * 0.7)) return false;
                goal = lead.position();
                return true;
            }
            List<ReindeerEntity> mates = r.herd(28);
            if (mates.isEmpty()) return false;
            Vec3 c = Vec3.ZERO;
            for (ReindeerEntity o : mates) c = c.add(o.position());
            c = c.scale(1.0 / mates.size());
            if (r.position().distanceToSqr(c) < radius * radius) return false;
            goal = c;
            return true;
        }
        @Override public void start() {
            double d = r.position().distanceTo(goal);
            Vec3 p = goal.add((r.getRandom().nextDouble() - 0.5) * 5, 0, (r.getRandom().nextDouble() - 0.5) * 5);
            r.setState(ReindeerEntity.IDLE);
            r.runTo(p.x, p.y, p.z, d > 20 ? 1.7 : 1.05);
        }
        @Override public boolean canContinueToUse() { return r.free() && !r.getNavigation().isDone(); }
    }

    // ------------------------------------------------------------------ pastar (procura grama e plantas, para, abaixa a cabeca e mastiga)
    static final class Graze extends Goal {
        final ReindeerEntity r;
        BlockPos target;
        int eatTicks, bites;
        Graze(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() {
            if (!r.free() || r.state() == ReindeerEntity.REST) return false;
            boolean wants = r.hungry() ? r.getRandom().nextInt(10) == 0 : r.getRandom().nextInt(700) == 0;   // as vezes belisca sem fome
            if (!wants) return false;
            target = findFood(r, 10);
            r.foodSearchFailed = target == null;
            return target != null;
        }
        @Override public void start() {
            bites = 0;
            eatTicks = 0;
            r.runTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.85);
        }
        @Override public boolean canContinueToUse() { return r.free() && target != null && bites < 4; }
        @Override public void tick() {
            Vec3 c = Vec3.atCenterOf(target);
            if (eatTicks == 0 && r.position().distanceToSqr(c) > 2.6 * 2.6) {
                if (r.getNavigation().isDone()) r.runTo(c.x, c.y, c.z, 0.85);
                return;
            }
            if (eatTicks == 0) { r.getNavigation().stop(); r.setState(ReindeerEntity.GRAZE); eatTicks = 50 + r.getRandom().nextInt(40); }
            r.getLookControl().setLookAt(c.x, c.y, c.z);
            if (--eatTicks == 1) {
                bite(r, target);
                bites++;
                // ainda com fome: a proxima planta perto (andando devagar, de cabeca baixa)
                if (r.hunger < 90 && r.getRandom().nextFloat() < 0.75f) {
                    BlockPos next = findFood(r, 4);
                    if (next != null) { target = next; eatTicks = 0; r.setState(ReindeerEntity.IDLE); r.runTo(next.getX() + 0.5, next.getY(), next.getZ() + 0.5, 0.6); return; }
                }
                bites = 99;
            }
        }
        @Override public void stop() { if (r.state() == ReindeerEntity.GRAZE) r.setState(ReindeerEntity.IDLE); target = null; }
    }

    // planta para comer perto (sorteia lugares em vez de varrer tudo: mais leve)
    static BlockPos findFood(ReindeerEntity r, int radius) {
        BlockPos base = r.blockPosition();
        for (int i = 0; i < 28; i++) {
            BlockPos p = base.offset(r.getRandom().nextInt(radius * 2 + 1) - radius, r.getRandom().nextInt(5) - 2, r.getRandom().nextInt(radius * 2 + 1) - radius);
            BlockState s = r.level().getBlockState(p);
            if (s.is(ReindeerEntity.FORAGE) && !s.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.MOSS_BLOCK)) return p;   // planta solta
            if ((s.isAir()) && r.level().getBlockState(p.below()).is(ReindeerEntity.FORAGE)) return p.below();       // grama no chao
        }
        return null;
    }

    static void bite(ReindeerEntity r, BlockPos p) {
        BlockState s = r.level().getBlockState(p);
        ServerLevel sl = (ServerLevel) r.level();
        boolean grief = sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 8, 0.25, 0.1, 0.25, 0.05);
        r.playSound(SoundEvents.GRASS_BREAK, 0.5f, 0.9f + r.getRandom().nextFloat() * 0.2f);
        r.eat(28);
        if (!grief) return;
        if (s.is(Blocks.GRASS_BLOCK)) { if (r.getRandom().nextInt(5) == 0) sl.setBlock(p, Blocks.DIRT.defaultBlockState(), 2); }
        else if (!s.is(Blocks.MOSS_BLOCK) && !s.is(Blocks.SWEET_BERRY_BUSH)) sl.destroyBlock(p, false);
    }

    // ------------------------------------------------------------------ cavar a neve para achar comida (no frio, sem grama a vista)
    static final class DigSnow extends Goal {
        final ReindeerEntity r;
        BlockPos snow;
        static final int DIG_TICKS = 84;   // uma volta da animacao "paw"
        int digTicks, phase;
        DigSnow(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() {
            if (!r.free() || !r.hungry() || !r.foodSearchFailed || r.getRandom().nextInt(8) != 0) return false;
            BlockPos base = r.blockPosition();
            for (int i = 0; i < 30; i++) {
                BlockPos p = base.offset(r.getRandom().nextInt(21) - 10, r.getRandom().nextInt(5) - 2, r.getRandom().nextInt(21) - 10);
                BlockState s = r.level().getBlockState(p);
                BlockState below = r.level().getBlockState(p.below());
                if ((s.is(Blocks.SNOW) && (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT) || below.is(Blocks.PODZOL) || below.is(Blocks.MOSS_BLOCK)))
                        || s.is(Blocks.SNOW_BLOCK) && r.level().getBlockState(p.above()).isAir()) { snow = p; return true; }
            }
            return false;
        }
        @Override public void start() { phase = 0; digTicks = 0; r.runTo(snow.getX() + 0.5, snow.getY(), snow.getZ() + 0.5, 0.85); }
        @Override public boolean canContinueToUse() { return r.free() && snow != null && phase < 3; }
        @Override public boolean requiresUpdateEveryTick() { return true; }   // DIG_TICKS conta ticks do jogo
        @Override public void tick() {
            Vec3 c = Vec3.atCenterOf(snow);
            r.getLookControl().setLookAt(c.x, c.y, c.z);
            if (phase == 0) {
                if (r.position().distanceToSqr(c) > 2.6 * 2.6) { if (r.getNavigation().isDone()) r.runTo(c.x, c.y, c.z, 0.85); return; }
                r.getNavigation().stop();
                r.setState(ReindeerEntity.DIG);
                phase = 1;
                digTicks = DIG_TICKS;
            }
            ServerLevel sl = (ServerLevel) r.level();
            if (phase == 1) {
                int beat = (DIG_TICKS - digTicks) % 42;   // 3 patadas de cada pata, a cada 12 ticks (animacao "paw")
                if (beat % 12 == 11 && beat < 36) {
                    sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), c.x, c.y + 0.2, c.z, 10, 0.3, 0.1, 0.3, 0.12);
                    sl.playSound(null, c.x, c.y, c.z, SoundEvents.SNOW_BREAK, SoundSource.NEUTRAL, 0.6f, 0.8f + r.getRandom().nextFloat() * 0.3f);
                }
                if (--digTicks <= 0) {
                    BlockState s = sl.getBlockState(snow);
                    if (sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
                        if (s.is(Blocks.SNOW)) {
                            int layers = s.getValue(SnowLayerBlock.LAYERS);
                            sl.setBlock(snow, layers > 1 ? s.setValue(SnowLayerBlock.LAYERS, layers - 1) : Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                    phase = 2;
                    digTicks = 40 + r.getRandom().nextInt(30);
                    r.setState(ReindeerEntity.GRAZE);   // achou: come o que estava embaixo
                }
            } else if (phase == 2 && --digTicks <= 0) {
                r.eat(35);
                r.foodSearchFailed = false;
                phase = 3;
            }
        }
        @Override public void stop() { if (r.state() == ReindeerEntity.DIG || r.state() == ReindeerEntity.GRAZE) r.setState(ReindeerEntity.IDLE); snow = null; }
    }

    // ------------------------------------------------------------------ descansar (deitada na neve; de noite muito mais; perto de outras deitadas tambem)
    static final class Rest extends Goal {
        final ReindeerEntity r;
        int ticks;
        boolean lying;
        Rest(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() {
            if (!r.free() || r.hungry() || r.restCooldown > 0 || !r.onGround() || r.isInWater() || r.isTamed() && r.follows() && r.ownerPlayer() != null && r.distanceToSqr(r.ownerPlayer()) > 64) return false;
            boolean night = r.level().isNight();
            int chance = night ? 80 : 1500;
            for (ReindeerEntity o : r.herd(8)) if (o.state() == ReindeerEntity.REST) { chance /= 3; break; }
            return r.getRandom().nextInt(Math.max(1, chance)) == 0;
        }
        @Override public void start() {
            boolean night = r.level().isNight();
            ticks = night ? 600 + r.getRandom().nextInt(1200) : 200 + r.getRandom().nextInt(400);
            lying = r.lyingAllowed();
            r.getNavigation().stop();
            r.setState(lying ? ReindeerEntity.REST : ReindeerEntity.IDLE);   // fora do frio descansa em pe
        }
        @Override public boolean canContinueToUse() {
            if (!r.free() || --ticks <= 0) return false;
            // de dia acorda mais facil (fome, manada indo embora)
            return !(r.hungry() && !r.level().isNight());
        }
        @Override public void tick() { if (r.getRandom().nextInt(200) == 0) r.getLookControl().setLookAt(r.getX() + r.getRandom().nextGaussian() * 5, r.getEyeY(), r.getZ() + r.getRandom().nextGaussian() * 5); }
        @Override public void stop() {
            if (r.state() == ReindeerEntity.REST) { r.setState(ReindeerEntity.IDLE); if (r.busyTicks <= 0) r.busyTicks = 28; }   // termina de levantar antes de andar
            r.restCooldown = 400 + r.getRandom().nextInt(600);
        }
    }

    // ------------------------------------------------------------------ social: carinho (mae e filhote, amigas) e briga de galhada entre machos
    static final class Social extends Goal {
        final ReindeerEntity r;
        ReindeerEntity other;
        boolean spar;
        int ticks;
        Social(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() {
            if (!r.free() || r.socialCooldown > 0 || r.state() != ReindeerEntity.IDLE || r.getRandom().nextInt(r.level().isNight() ? 2000 : 500) != 0) return false;
            other = null;
            for (ReindeerEntity o : r.herd(8)) {
                if (!o.free() || o.state() != ReindeerEntity.IDLE || o.socialCooldown > 0) continue;
                boolean family = o.getUUID().equals(r.motherId) || r.getUUID().equals(o.motherId);
                if (other == null || family) other = o;
                if (family) break;
            }
            if (other == null) return false;
            spar = r.male() && other.male() && !r.isBaby() && !other.isBaby() && r.antlerStage() >= 2 && !r.level().isNight() && r.getRandom().nextInt(3) == 0;
            return true;
        }
        @Override public void start() { ticks = 0; r.getNavigation().moveTo(other, 0.8); }
        @Override public boolean canContinueToUse() { return other != null && other.isAlive() && ticks < 160 && (r.free() || r.busyWith == other); }
        @Override public void tick() {
            ticks++;
            r.getLookControl().setLookAt(other, 30, 30);
            if (r.busyWith == null && r.distanceToSqr(other) < (spar ? 3.4 * 3.4 : 2.2 * 2.2)) {
                r.getNavigation().stop();
                int len = spar ? ReindeerEntity.SPAR_TICKS : 40;
                int st = spar ? ReindeerEntity.SPAR : ReindeerEntity.NUZZLE;
                r.busyWith = other; r.busyTicks = len; r.setState(st);
                other.busyWith = r; other.busyTicks = len; other.setState(st);
                other.getNavigation().stop();
                r.socialCooldown = other.socialCooldown = 1200 + r.getRandom().nextInt(1200);
                ticks = 999;
            } else if (r.busyWith == null && r.getNavigation().isDone()) r.getNavigation().moveTo(other, 0.8);
        }
        @Override public void stop() { other = null; }
    }

    // ------------------------------------------------------------------ curiosa: chega perto de um jogador parado (e agachado, se nao conhece)
    static final class Curious extends Goal {
        final ReindeerEntity r;
        Player target;
        int ticks;
        Curious(ReindeerEntity r) { this.r = r; setFlags(MOVE_LOOK); }
        @Override public boolean canUse() {
            if (!r.free() || r.curiousCooldown > 0 || r.curiosity() < 0.35f || r.getRandom().nextInt(200) != 0) return false;
            target = r.level().getNearestPlayer(TargetingConditions.forNonCombat().range(12), r);
            if (target == null || target.isSpectator()) return false;
            boolean hat = com.bino.binoschristmas.hat.SantaHatItem.wearing(target);
            boolean still = target.getDeltaMovement().horizontalDistanceSqr() < 0.003 || target.isShiftKeyDown();
            return (still || hat) && (r.familiarWith(target) || target.isShiftKeyDown() || hat);
        }
        @Override public void start() { ticks = 0; r.getNavigation().moveTo(target, 0.6); }
        @Override public boolean canContinueToUse() { return target != null && target.isAlive() && r.free() && ticks < 160 && !target.isSprinting(); }
        @Override public void tick() {
            ticks++;
            r.getLookControl().setLookAt(target, 20, 20);
            if (r.distanceToSqr(target) < 3.2 * 3.2) r.getNavigation().stop();
            else if (r.getNavigation().isDone() && ticks < 80) r.getNavigation().moveTo(target, 0.6);
        }
        @Override public void stop() { target = null; r.curiousCooldown = 1200 + r.getRandom().nextInt(1800); }
    }

    // ------------------------------------------------------------------ passear (devagar, mais de dia, menos de noite)
    static final class Wander extends WaterAvoidingRandomStrollGoal {
        final ReindeerEntity r;
        Wander(ReindeerEntity r) { super(r, 0.8, 0.001f); this.r = r; setInterval(140); }
        @Override public boolean canUse() {
            if (!r.free() || r.state() == ReindeerEntity.REST) return false;
            setInterval(r.level().isNight() ? 400 : 120 + (int) ((1 - r.curiosity()) * 80));
            return super.canUse();
        }
        @Override public void start() { r.setState(ReindeerEntity.IDLE); super.start(); }
    }

    @SuppressWarnings("unused")
    private static boolean cold(Holder<Biome> b) { return ReindeerEntity.coldBiome(b); }
}
