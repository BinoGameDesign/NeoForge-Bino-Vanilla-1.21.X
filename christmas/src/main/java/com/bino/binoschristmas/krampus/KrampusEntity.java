package com.bino.binoschristmas.krampus;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.cane.CandyBallEntity;
import com.bino.binoschristmas.icicle.IcicleBlock;
import com.bino.binoschristmas.missions.Missions;
import com.bino.binoschristmas.missions.Secrets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// Krampus, o chefe do Natal (proposta aprovada em 23/12). Ele so faz uma coisa por vez: cada golpe e uma "acao" (Act) com a
// duracao da animacao de mesmo nome no krampus.bbmodel, e os numeros de tick abaixo sao os pontos dessas animacoes.
//   fase 1 (100 a 50% da vida): pancada, arrastao, bola de neve gigante, sinos
//   troca (4 s sem levar dano): puxa a bengala das costas, crava no chao e levanta dois bonecos de neve
//   fase 2: varrida, cravada, gancho, bola doce, arrastao, sinos
public class KrampusEntity extends Monster {
    /** 1 bloco = 16 px do Blockbench / SCALE */
    public static final float SCALE = 1.7f;
    static final float PX = SCALE / 16f;

    // ------------------------------------------------------------------ balanceamento
    static final double HEALTH = 300, ARMOR = 6;
    static final double EXTRA_PLAYER = 0.5;              // +50% de vida por jogador alem do primeiro
    static final float SLAM = 12, DASH = 10, BALL = 8, SWEEP = 9, PLUNGE = 14, HOOK = 8;
    static final float STUCK_BONUS = 1.5f;               // dano a mais com a bengala presa no chao
    static final float FROM_MOBS = 0.25f, TO_MOBS = 2;    // contra golem e outros mobs: leva 1/4 do dano e bate o dobro. Jogador fica de fora
    static final int STUN_EVERY = 300, LEAVE_AFTER = 600;
    static final float SNOWBALL_FREEZE = 40;
    public static final int COOKIE = 80, COOKIE_SAFE = 200;
    static final double FAR = 14, SCENE_RANGE = 32, LEASH = 40;

    public enum Act {
        NONE("", 0), ARRIVAL("arrival", 180), DEATH("death", 160), LEAVE("leave", 52), ROAR("roar", 48), SLAM("slam", 58),
        DASH_IN("dash_in", 16), DASH_RUN("dash_run", 30), DASH_END("dash_end", 14), STUN("stun", 46), THROW("throw", 38), BELLS("bells", 48),
        DRAW("draw_cane", 80), CANDY("candy", 38), SWEEP("sweep", 36), PLUNGE("plunge", 88), HOOK("hook", 42);
        public final String anim; public final int ticks;
        Act(String anim, int ticks) { this.anim = anim; this.ticks = ticks; }
        /** nesses ninguem machuca ele */
        boolean safe() { return this == ARRIVAL || this == DEATH || this == LEAVE || this == DRAW; }
    }
    private static final Act[] ACTS = Act.values();

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(KrampusEntity.class, EntityDataSerializers.INT);      // acao + contador * 32
    private static final EntityDataAccessor<Integer> SINCE = SynchedEntityData.defineId(KrampusEntity.class, EntityDataSerializers.INT);    // hora do mundo em que ela comecou
    private static final EntityDataAccessor<Boolean> CANE = SynchedEntityData.defineId(KrampusEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> REACH = SynchedEntityData.defineId(KrampusEntity.class, EntityDataSerializers.FLOAT);    // ate onde o gancho estica (blocos)

    // servidor
    private int actTick, cooldown = 30, unreachable, lastStun = -STUN_EVERY, alone, crowd = 1;
    private Act last = Act.NONE;
    private final Set<Integer> struck = new HashSet<>();
    private Vec3 dashFrom = Vec3.ZERO;
    private double dashLeft;
    private int dashStuck;
    @Nullable private LivingEntity hooked;
    @Nullable private DamageSource killer;
    private boolean ending;
    private record Mark(Vec3 at, float radius, int until, Vector3f color) {}
    private final List<Mark> marks = new ArrayList<>();
    private final Set<UUID> viewers = new HashSet<>();   // vendo a cena agora: nao levam dano

    // cliente (o desenho le daqui)
    public Act act = Act.NONE, prevAct = Act.NONE;
    public int actAge = 1000, prevAge, breathAt = 100;
    public float walked, walkedO;

    public KrampusEntity(EntityType<? extends KrampusEntity> type, Level level) {
        super(type, level);
        xpReward = 250;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ARMOR, ARMOR).add(Attributes.ATTACK_DAMAGE, 10)
                .add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.FOLLOW_RANGE, LEASH).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.5)
                .add(Attributes.SAFE_FALL_DISTANCE, 20).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACT, 0); b.define(SINCE, 0); b.define(CANE, false); b.define(REACH, 0f);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 24f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public Act currentAct() { return ACTS[entityData.get(ACT) & 31]; }
    public boolean hasCane() { return entityData.get(CANE); }
    public float reach() { return entityData.get(REACH); }

    void start(Act a) {
        entityData.set(SINCE, (int) level().getGameTime());
        entityData.set(ACT, a.ordinal() | (((entityData.get(ACT) >> 5) + 1) & 0xffff) << 5);
        actTick = 0;
        struck.clear();
        hooked = null;
        if (a != Act.NONE) { getNavigation().stop(); last = a == Act.DASH_RUN || a == Act.DASH_END || a == Act.STUN ? Act.DASH_IN : a; }
    }

    /** ponto preso ao corpo (direita, frente e cima, em px do Blockbench) no mundo */
    public Vec3 at(double right, double fwd, double up) {
        float r = yBodyRot * Mth.DEG_TO_RAD;
        double f = fwd * PX, s = right * PX;
        return position().add(-Mth.sin(r) * f - Mth.cos(r) * s, up * PX, Mth.cos(r) * f - Mth.sin(r) * s);
    }

    // ================================================================== nascer, acompanhar os jogadores, ir embora

    /** manda a cena (chegada ou morte) para quem esta perto */
    void showScene() {
        viewers.clear();
        for (ServerPlayer p : ((ServerLevel) level()).players())
            if (!p.isSpectator() && p.isAlive() && p.distanceToSqr(this) < SCENE_RANGE * SCENE_RANGE) {
                viewers.add(p.getUUID());
                PacketDistributor.sendToPlayer(p, new KrampusEvents.Scene(getId()));
            }
    }

    public void skip(Player p) { viewers.remove(p.getUUID()); }
    public boolean protects(Entity e) { return (currentAct() == Act.ARRIVAL || currentAct() == Act.DEATH) && viewers.contains(e.getUUID()); }

    private void eachSecond() {
        ServerLevel sl = (ServerLevel) level();
        int near = 0;
        boolean anyone = false;
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double d = p.distanceToSqr(this);
            if (d < SCENE_RANGE * SCENE_RANGE) near++;
            anyone |= d < LEASH * LEASH;
        }
        alone = anyone ? 0 : alone + 20;
        if (near > crowd) {   // chegou mais gente: a vida maxima so sobe
            crowd = near;
            AttributeInstance hp = getAttribute(Attributes.MAX_HEALTH);
            float part = getHealth() / getMaxHealth();
            hp.addOrReplacePermanentModifier(new AttributeModifier(BinosChristmas.id("krampus_crowd"), EXTRA_PLAYER * (crowd - 1), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            setHealth(getMaxHealth() * part);
        }
        if (alone >= LEAVE_AFTER && currentAct() == Act.NONE) start(Act.LEAVE);
    }

    private void dropSkull() {
        ItemEntity it = spawnAtLocation(ChristmasRegistry.RUDOLPH_SKULL_ITEM.get());
        if (it != null) { it.setGlowingTag(true); it.setUnlimitedLifetime(); }
    }

    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override
    public void checkDespawn() {
        if (level().getDifficulty() == Difficulty.PEACEFUL && currentAct() != Act.DEATH) { dropSkull(); collapseMinions(); discard(); }
    }

    // ================================================================== tempo

    @Override
    public void tick() {
        super.tick();
        if (getRemainingFireTicks() > 60) setRemainingFireTicks(60);   // o gelo dele apaga o fogo em 3 s
        if (level().isClientSide) { clientTick(); return; }
        if (tickCount % 20 == 0) eachSecond();
        ServerLevel sl = (ServerLevel) level();
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark m = it.next();
            if (tickCount > m.until) { it.remove(); continue; }
            if ((m.until - tickCount) % 3 != 0) continue;
            int n = (int) (m.radius * 14);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                sl.sendParticles(new DustParticleOptions(m.color, 1.1f), m.at.x + Math.cos(a) * m.radius, m.at.y + 0.08, m.at.z + Math.sin(a) * m.radius, 1, 0, 0, 0, 0);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        Act a = currentAct();
        boolean free = a == Act.NONE;
        goalSelector.setControlFlag(Goal.Flag.MOVE, free);
        goalSelector.setControlFlag(Goal.Flag.LOOK, free);
        if (free) { think(); return; }
        getNavigation().stop();
        setSpeed(0); setZza(0); setXxa(0);
        if (a != Act.DASH_RUN) setDeltaMovement(0, getDeltaMovement().y, 0);
        run(a, actTick);
        if (currentAct() == a && !isRemoved()) {
            yBodyRot = yHeadRot = getYRot();
            if (++actTick >= a.ticks) finish(a);
        }
    }

    private void finish(Act a) {
        switch (a) {
            case DASH_IN -> { start(Act.DASH_RUN); return; }
            case DASH_RUN -> { start(Act.DASH_END); return; }
            case DEATH -> { reallyDie(); return; }
            case LEAVE -> { discard(); return; }
            default -> {}
        }
        start(Act.NONE);
        cooldown = (hasCane() ? 10 : 18) + random.nextInt(14);
    }

    // ================================================================== escolher o golpe

    private void think() {
        LivingEntity t = getTarget();
        if (t == null || !t.isAlive()) return;
        double d = Math.max(0, Math.sqrt(Mth.square(t.getX() - getX()) + Mth.square(t.getZ() - getZ())) - 1.0), dy = t.getY() - getY();
        getLookControl().setLookAt(t, 30f, 30f);
        if (tickCount % 8 == 0) {
            if (d < 2) getNavigation().stop();
            else {
                boolean ok = getNavigation().moveTo(t, d > FAR ? 1.7 : 1.05);
                var path = getNavigation().getPath();
                unreachable = d > 3 && (!ok || path == null || !path.canReach()) || dy > 4 ? unreachable + 8 : 0;
            }
        }
        if (--cooldown > 0) return;
        boolean see = hasLineOfSight(t), high = unreachable > 50, cane = hasCane(), level = Math.abs(dy) < 2.5;
        Act pick = Act.NONE;
        float total = 0;
        Act[] options = cane ? new Act[]{Act.SWEEP, Act.PLUNGE, Act.HOOK, Act.CANDY, Act.DASH_IN, Act.BELLS} : new Act[]{Act.SLAM, Act.DASH_IN, Act.THROW, Act.BELLS};
        for (Act o : options) {
            float w = switch (o) {
                case SLAM -> !high && level && d <= 4 ? 5 : 0;
                case SWEEP -> !high && level && d <= 5 ? 4 : 0;
                case PLUNGE -> !high && level && d <= 6 ? 3 : 0;
                case HOOK -> see && d >= 6 && d <= 14 ? 3 : 0;
                case DASH_IN -> !high && see && level && onGround() && d >= 5 && d <= 12 ? 3 : 0;
                case THROW, CANDY -> see && (high || d >= 8) && d <= 24 ? 3 : 0;
                default -> d <= 24 ? 1.3f : 0;
            };
            if (o == last) w *= 0.25f;
            total += w;
            if (w > 0 && random.nextFloat() * total < w) pick = o;   // sorteio com peso
        }
        if (pick != Act.NONE) start(pick);
    }

    private void face(float speed) {
        LivingEntity t = getTarget();
        if (t == null) return;
        float want = (float) (Mth.atan2(t.getZ() - getZ(), t.getX() - getX()) * Mth.RAD_TO_DEG) - 90f;
        setYRot(Mth.approachDegrees(getYRot(), want, speed));
    }

    // ================================================================== os golpes, tick a tick

    private void run(Act a, int t) {
        switch (a) {
            case ARRIVAL -> arrival(t);
            case DEATH -> dying(t);
            case LEAVE -> { if (t == 14) sound(ChristmasRegistry.KRAMPUS_BURST.get(), 1.5f, 0.8f); if (t == 34) { dropSkull(); collapseMinions(); } snow(at(0, 0, 2), 6, 1.2); }
            case ROAR -> { face(6); if (t == 11) sound(ChristmasRegistry.KRAMPUS_ROAR.get(), 3f, 1f); }
            case SLAM -> slam(t);
            case DASH_IN -> {
                face(t < 11 ? 20 : 3);
                if (t == 4) sound(ChristmasRegistry.KRAMPUS_CHAIN.get(), 1.2f, 0.8f);
                if (t == 15) {
                    LivingEntity x = getTarget();
                    dashLeft = x == null ? 9 : Mth.clamp(distanceTo(x) + 4, 8, 17);
                    dashStuck = 0;
                    sound(ChristmasRegistry.KRAMPUS_DASH.get(), 2f, 1f);
                }
            }
            case DASH_RUN -> dash(t);
            case STUN -> { if (t == 0) { sound(ChristmasRegistry.KRAMPUS_CRACK.get(), 2f, 0.8f); snow(at(0, 26, 24), 50, 1.2); } }
            case THROW -> {
                if (t < 23) face(12);
                if (t == 6) { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 1f, 1.2f); snow(at(16, 21, 2), 20, 0.5); }
                if (t == 23) throwBall(new KrampusSnowball(this, at(9, 22, 36)));
            }
            case CANDY -> {
                if (t < 24) face(12);
                if (t == 8) sound(ChristmasRegistry.CANE_CHARGE.get(), 1.5f, 0.8f);
                if (t == 24) {
                    Vec3 from = at(9, 28, 50);
                    Vec3 to = lead(from);
                    level().addFreshEntity(CandyBallEntity.shoot(this, from, to));
                    marks.add(new Mark(to, 3f, tickCount + 26, new Vector3f(1f, 0.45f, 0.7f)));
                    sound(ChristmasRegistry.CANE_THROW.get(), 1.6f, 0.8f);
                }
            }
            case BELLS -> bells(t);
            case DRAW -> draw(t);
            case SWEEP -> sweep(t);
            case PLUNGE -> plunge(t);
            case HOOK -> hook(t);
            default -> {}
        }
    }

    private void slam(int t) {
        if (t < 13) face(14);
        if (t == 3) sound(ChristmasRegistry.KRAMPUS_CHAIN.get(), 1.2f, 0.9f);
        if (t == 15) sound(ChristmasRegistry.KRAMPUS_SWING.get(), 1.6f, 0.7f);
        if (t == 18) impact(at(0, 23, 0), 3.0, SLAM, 0.55);
        if (t == 24 || t == 31 || t == 39) { sound(ChristmasRegistry.KRAMPUS_CHAIN.get(), 0.9f, 1f); snow(at(0, 23, 2), 12, 1.2); }
        if (t == 49) { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 1f, 1.1f); snow(at(0, 23, 2), 30, 1.3); }
    }

    /** golpe no chao: quem esta no circulo leva dano e sobe */
    private void impact(Vec3 c, double r, float dmg, double lift) {
        for (LivingEntity e : around(c, r, 2.2)) if (hit(e, dmg)) push(e, c, 0.5, lift);
        ground(c, r);
        sound(ChristmasRegistry.KRAMPUS_SLAM.get(), 2.2f, 1f);
    }

    private void dash(int t) {
        Vec3 dir = Vec3.directionFromRotation(0, getYRot());
        double before = t == 0 ? 0 : Math.sqrt(Mth.square(getX() - dashFrom.x) + Mth.square(getZ() - dashFrom.z));   // quanto andou no tick passado
        dashFrom = position();
        dashLeft -= before;
        dashStuck = t > 1 && before < 0.25 ? dashStuck + 1 : 0;
        setDeltaMovement(dir.x * 0.95, getDeltaMovement().y, dir.z * 0.95);
        hasImpulse = true;
        if (t % 2 == 0) { snow(at(0, -6, 2), 10, 0.9); if (t % 4 == 0) sound(ChristmasRegistry.KRAMPUS_STEP.get(), 1.4f, 1.1f); }
        for (LivingEntity e : around(at(0, 10, 0), 2.4, 3.5)) if (struck.add(e.getId()) && hit(e, DASH)) push(e, position(), 1.3, 0.45);
        if (dashStuck >= 2) {   // parede ou arvore
            boolean stun = tickCount - lastStun >= STUN_EVERY;
            if (stun) lastStun = tickCount;
            start(stun ? Act.STUN : Act.DASH_END);
        } else if (dashLeft <= 0 || !onGround() && fallDistance > 2) start(Act.DASH_END);
    }

    private void bells(int t) {
        face(5);
        if (t >= 11 && t <= 34 && t % 4 == 3) sound(ChristmasRegistry.KRAMPUS_BELLS.get(), 2.2f, 0.7f + random.nextFloat() * 0.15f);
        if (t < 14 || t > 34 || (t - 14) % 4 != 0) return;   // 6 pingentes
        LivingEntity x = getTarget();
        LivingEntity target = x;
        List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(26), e -> e == target || e instanceof Player && canAttack(e));   // canAttack tira criativo e espectador
        if (!near.isEmpty()) x = near.get(random.nextInt(near.size()));
        if (x == null) return;
        boolean direct = t == 14 || t == 26;   // dois caem onde o jogador vai estar, o resto em volta
        double a = random.nextDouble() * Math.PI * 2, r = direct ? 0 : 1.5 + random.nextDouble() * 2.5;
        BlockPos base = BlockPos.containing(x.getX() + Math.cos(a) * r, x.getY(), x.getZ() + Math.sin(a) * r);
        for (int i = 0; i < 4 && !level().getBlockState(base).getCollisionShape(level(), base).isEmpty(); i++) base = base.above();
        for (int i = 0; i < 6 && level().getBlockState(base.below()).getCollisionShape(level(), base.below()).isEmpty(); i++) base = base.below();
        int up = 0;
        while (up < 11 && level().getBlockState(base.above(up + 1)).isAir()) up++;
        if (up < 4) return;   // teto baixo demais
        BlockPos top = base.above(up);
        BlockState ice = ChristmasRegistry.ICICLE.get().defaultBlockState().setValue(IcicleBlock.SIZE, 2);
        FallingBlockEntity fb = FallingBlockEntity.fall(level(), top, ice);
        fb.setHurtsEntities(1.2f, 9);
        fb.disableDrop();
        fb.setDeltaMovement(0, 0.12, 0);   // da um respiro antes de despencar
        marks.add(new Mark(Vec3.atBottomCenterOf(base), 0.9f, tickCount + 26, new Vector3f(1f, 1f, 1f)));
    }

    private void draw(int t) {
        if (t == 8) sound(ChristmasRegistry.KRAMPUS_ROAR.get(), 3f, 0.9f);
        if (t == 30 || t == 34) sound(ChristmasRegistry.KRAMPUS_CHAIN.get(), 1.4f, 0.8f);
        if (t == 37) { entityData.set(CANE, true); sound(ChristmasRegistry.KRAMPUS_BURST.get(), 2f, 0.9f); snow(at(-3, -9, 24), 70, 1.0); }
        if (t == 42 || t == 48) sound(ChristmasRegistry.KRAMPUS_SWING.get(), 1.5f, 1.1f);
        if (t == 61) {
            Vec3 c = at(9, 21, 0);
            ground(c, 3.5);
            sound(ChristmasRegistry.KRAMPUS_SLAM.get(), 2.5f, 0.8f);
            for (LivingEntity e : around(position(), 6, 3)) push(e, position(), 1.1, 0.4);   // so afasta
            minion(at(34, 14, 0)); minion(at(-34, 14, 0));
        }
    }

    private void minion(Vec3 p) {
        SnowGolem g = EntityType.SNOW_GOLEM.create(level());
        if (g == null) return;
        BlockPos b = BlockPos.containing(p);
        for (int i = 0; i < 4 && !level().getBlockState(b).getCollisionShape(level(), b).isEmpty(); i++) b = b.above();
        for (int i = 0; i < 4 && level().getBlockState(b.below()).getCollisionShape(level(), b.below()).isEmpty(); i++) b = b.below();
        g.moveTo(p.x, b.getY(), p.z, getYRot(), 0);
        EvilSnowman.make(g);
        level().addFreshEntity(g);
        g.setTarget(getTarget());
        snow(g.position().add(0, 0.6, 0), 80, 0.7);
    }

    private void collapseMinions() {
        for (SnowGolem g : level().getEntitiesOfClass(SnowGolem.class, getBoundingBox().inflate(64), EvilSnowman::is)) EvilSnowman.collapse(g);
    }

    // ------------------------------------------------------------------ bengala

    // varrida: angulo da bengala em volta dele em cada tick (0 = frente, sobe para a esquerda dele). Ele gira pela esquerda.
    private static float caneAngle(float t) {
        float[][] k = {{12, -181}, {17.2f, 49}, {20, 210}, {22.4f, 304}};
        for (int i = 0; i < 3; i++) if (t <= k[i + 1][0]) return Mth.lerp(Mth.clamp((t - k[i][0]) / (k[i + 1][0] - k[i][0]), 0, 1), k[i][1], k[i + 1][1]);
        return 304;
    }

    private void sweep(int t) {
        if (t < 11) face(12);
        if (t == 12) sound(ChristmasRegistry.KRAMPUS_SWING.get(), 2f, 0.6f);
        if (t < 13 || t > 23) return;
        float a0 = caneAngle(t - 1), a1 = caneAngle(t), r = getYRot() * Mth.DEG_TO_RAD;
        for (LivingEntity e : around(position(), 5.6, 3)) {
            if (e.getY() - getY() > 0.65) continue;   // pulou: a bengala passa por baixo
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            float ang = (float) (Mth.atan2(dx * Mth.cos(r) + dz * Mth.sin(r), -dx * Mth.sin(r) + dz * Mth.cos(r)) * Mth.RAD_TO_DEG);
            boolean passed = false;
            for (int k = 0; k < 2; k++) passed |= ang + 360 * k > a0 && ang + 360 * k <= a1;
            if (passed && struck.add(e.getId()) && hit(e, SWEEP)) push(e, position(), 1.0, 0.35);
        }
        float w = (getYRot() - a1) * Mth.DEG_TO_RAD;
        snow(position().add(-Mth.sin(w) * 4.6, 0.3, Mth.cos(w) * 4.6), 8, 0.5);
    }

    private void plunge(int t) {
        if (t < 16) face(12);
        if (t == 17) sound(ChristmasRegistry.KRAMPUS_SWING.get(), 1.8f, 0.7f);
        if (t == 21) impact(at(3, 31, 0), 2.6, PLUNGE, 0.6);
        if (t == 34 || t == 45 || t == 56 || t == 65 || t == 71) { sound(ChristmasRegistry.KRAMPUS_CHAIN.get(), 0.9f, 0.9f); snow(at(3, 31, 2), 10, 0.6); }
        if (t == 79) { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 1.2f, 1f); snow(at(3, 31, 2), 40, 0.9); }
    }

    private void hook(int t) {
        LivingEntity x = getTarget();
        if (t < 13) face(16);
        if (t == 13) {   // mira travada: da para sair de lado
            float d = x == null ? 10 : (float) Mth.clamp(distanceTo(x) + 0.5, 5, 14.5);
            entityData.set(REACH, d);
            sound(ChristmasRegistry.KRAMPUS_HOOK.get(), 1.8f, 1f);
        }
        Vec3 dir = Vec3.directionFromRotation(0, getYRot()), side = new Vec3(-dir.z, 0, dir.x);
        if (t >= 16 && t <= 19 && hooked == null) {
            double len = reach() * (t - 14) / 5.0;
            for (LivingEntity e : around(position().add(dir.scale(len / 2)), len / 2 + 1, 3.5)) {
                Vec3 v = e.position().subtract(position());
                if (v.dot(dir) < 1 || v.dot(dir) > len + 0.8 || Math.abs(v.dot(side)) > 1.1 || !hasLineOfSight(e)) continue;
                if (hit(e, HOOK)) hooked = e;
                break;
            }
        }
        if (hooked != null && t >= 20 && t <= 30) {   // puxa ate a frente dele
            Vec3 to = position().add(dir.scale(3.2)).subtract(hooked.position());
            if (!hooked.isAlive() || to.horizontalDistance() < 0.8 || hooked.distanceTo(this) > 18) { hooked = null; return; }
            Vec3 v = to.scale(1.0 / Math.max(2, 31 - t)).multiply(1.5, 1, 1.5);
            hooked.setDeltaMovement(v.x, Mth.clamp(to.y * 0.2 + 0.12, -0.3, 0.5), v.z);
            hooked.hurtMarked = true;
            hooked.fallDistance = 0;
        }
    }

    // ------------------------------------------------------------------ utilidades de combate

    private List<LivingEntity> around(Vec3 c, double r, double height) {
        return level().getEntitiesOfClass(LivingEntity.class, new AABB(c.x - r - 1, c.y - 1.5, c.z - r - 1, c.x + r + 1, c.y + height, c.z + r + 1), e -> {
            if (e == this || !e.isAlive() || EvilSnowman.is(e) || e.isSpectator()) return false;
            double reach = r + e.getBbWidth() / 2;
            return Mth.square(e.getX() - c.x) + Mth.square(e.getZ() - c.z) <= reach * reach;
        });
    }

    static float against(Entity e) { return e instanceof Player ? 1 : TO_MOBS; }
    private boolean hit(LivingEntity e, float dmg) { return e.hurt(damageSources().mobAttack(this), dmg * against(e) * (level().getDifficulty() == Difficulty.HARD ? 1.15f : 1f)); }

    private static void push(LivingEntity e, Vec3 from, double strength, double lift) {
        Vec3 d = new Vec3(e.getX() - from.x, 0, e.getZ() - from.z);
        double k = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        d = d.lengthSqr() < 1e-4 ? Vec3.ZERO : d.normalize().scale(strength * k);
        e.setDeltaMovement(d.x, lift * k, d.z);
        e.hurtMarked = true;
    }

    /** onde o alvo deve estar quando a bola cair, no chao */
    private Vec3 lead(Vec3 from) {
        LivingEntity t = getTarget();
        if (t == null) return at(0, 100, 0);
        double ticks = Math.min(34, from.distanceTo(t.position()) * 0.9 + 8);
        Vec3 v = new Vec3(t.getX() - t.xo, 0, t.getZ() - t.zo);
        if (t instanceof ServerPlayer p) v = p.getKnownMovement().multiply(1, 0, 1);
        if (v.length() > 0.3) v = v.normalize().scale(0.3);
        return t.position().add(v.scale(ticks * 0.6));
    }

    private void throwBall(Projectile ball) {
        Vec3 from = ball.position();
        ball.setDeltaMovement(CandyBallEntity.launch(from, lead(from).add(0, 0.8, 0)));
        level().addFreshEntity(ball);
        sound(ChristmasRegistry.KRAMPUS_THROW.get(), 1.8f, 0.8f);
    }

    private void sound(SoundEvent s, float volume, float pitch) { playSound(s, volume, pitch * (0.96f + random.nextFloat() * 0.08f)); }

    private void snow(Vec3 p, int n, double spread) {
        ServerLevel sl = (ServerLevel) level();
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), p.x, p.y, p.z, n, spread * 0.5, 0.2, spread * 0.5, 0.2);
        sl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y + 0.2, p.z, n / 2, spread * 0.5, 0.3, spread * 0.5, 0.06);
    }

    private void ground(Vec3 c, double r) {
        ServerLevel sl = (ServerLevel) level();
        BlockState b = level().getBlockState(BlockPos.containing(c.x, getY() - 0.3, c.z));
        if (b.isAir()) b = Blocks.SNOW_BLOCK.defaultBlockState();
        ParticleOptions dirt = new BlockParticleOption(ParticleTypes.BLOCK, b);
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40;
            sl.sendParticles(dirt, c.x + Math.cos(a) * r * 0.8, c.y + 0.15, c.z + Math.sin(a) * r * 0.8, 2, 0.15, 0.1, 0.15, 0.15);
            if (i % 2 == 0) sl.sendParticles(ParticleTypes.POOF, c.x + Math.cos(a) * r * 0.5, c.y + 0.1, c.z + Math.sin(a) * r * 0.5, 0, Math.cos(a), 0.25, Math.sin(a), 0.28);
        }
        snow(c, 60, r * 0.6);
    }

    // ================================================================== levar dano, trocar de fase

    @Override
    public boolean isInvulnerableTo(DamageSource s) {
        if (s.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return currentAct() == Act.DEATH && !s.is(DamageTypes.FELL_OUT_OF_WORLD);
        return super.isInvulnerableTo(s) || currentAct().safe() || s.is(DamageTypes.FALLING_STALACTITE) || s.is(DamageTypes.IN_WALL) || s.is(DamageTypes.FREEZE) || EvilSnowman.is(s.getEntity());
    }

    @Override
    public boolean hurt(DamageSource s, float amount) {
        if (s.is(DamageTypeTags.IS_FIRE)) amount *= 2;
        if (s.getEntity() instanceof LivingEntity e && !(e instanceof Player)) amount *= FROM_MOBS;
        if (currentAct() == Act.PLUNGE && actTick > 21 && actTick < 79) amount *= STUCK_BONUS;
        if (s.is(DamageTypeTags.IS_PROJECTILE) && unreachable > 50) amount *= 0.5f;   // de cima da torre nao vale tudo
        return super.hurt(s, amount);
    }

    @Override
    protected void actuallyHurt(DamageSource s, float amount) {
        super.actuallyHurt(s, amount);
        if (level().isClientSide || hasCane() || s.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || getHealth() > getMaxHealth() / 2) return;
        setHealth(getMaxHealth() / 2);
        start(Act.DRAW);
    }

    @Override protected net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() { return net.minecraft.world.level.storage.loot.BuiltInLootTables.EMPTY; }   // o premio sai em reallyDie
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() { if (currentAct() == Act.NONE) super.pushEntities(); }
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance e) { return e.getEffect().value().isBeneficial(); }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity e) { return false; }
    @Override public boolean fireImmune() { return false; }
    @Override public boolean killedEntity(ServerLevel l, LivingEntity e) {
        if (e instanceof Player && !currentAct().safe() && getTarget() == e) start(Act.ROAR);
        return super.killedEntity(l, e);
    }

    // ================================================================== chegada e morte

    private void arrival(int t) {
        switch (t) {
            case 2 -> sound(ChristmasRegistry.KRAMPUS_CREAK.get(), 1.5f, 1.2f);
            case 28 -> sound(ChristmasRegistry.KRAMPUS_BELLS.get(), 2f, 0.5f);
            case 34 -> sound(ChristmasRegistry.KRAMPUS_WIND.get(), 3f, 0.8f);
            case 88 -> { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 2.5f, 0.6f); snow(at(0, 0, 8), 160, 2); }
            case 92 -> { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 2f, 1f); snow(at(12, 26, 1), 60, 0.6); }
            case 99, 110 -> { sound(ChristmasRegistry.KRAMPUS_STEP.get(), 2f, 0.7f); snow(at(t == 99 ? 12 : -13, 24, 1), 24, 0.6); }
            case 104 -> { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 2f, 0.9f); snow(at(-13, 20, 1), 60, 0.6); }
            case 113, 121 -> { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 2.4f, 0.7f); sound(ChristmasRegistry.KRAMPUS_CHAIN.get(), 1.6f, 0.7f); snow(at(0, 0, 4), 140, 2); }
            case 140 -> { sound(ChristmasRegistry.KRAMPUS_ROAR.get(), 4f, 0.85f); ground(position(), 4); }
            default -> {}
        }
        if (t == 179) viewers.clear();
    }

    // o golpe final nao mata na hora: primeiro a cena, depois (reallyDie) a morte de verdade, com XP e premio
    @Override
    public void die(DamageSource s) {
        if (ending || level().isClientSide || s.is(DamageTypes.FELL_OUT_OF_WORLD)) { super.die(s); return; }
        if (currentAct() == Act.DEATH) return;
        killer = s;
        setHealth(1);
        clearFire();
        entityData.set(CANE, true);
        marks.clear();
        start(Act.DEATH);
        showScene();
    }

    private void dying(int t) {
        switch (t) {
            case 1 -> { sound(ChristmasRegistry.KRAMPUS_ROAR.get(), 3f, 0.6f); collapseMinions(); }
            case 30 -> { sound(ChristmasRegistry.KRAMPUS_CRACK.get(), 2.4f, 0.9f); snow(at(-12, 4, 24), 40, 0.6); }
            case 46 -> { sound(ChristmasRegistry.KRAMPUS_CRACK.get(), 2.4f, 0.75f); snow(at(12, 4, 24), 40, 0.6); }
            case 39, 54 -> { sound(ChristmasRegistry.KRAMPUS_STEP.get(), 2f, 0.6f); snow(at(t == 39 ? -26 : 26, 8, 1), 24, 0.8); }
            case 64 -> sound(ChristmasRegistry.KRAMPUS_CREAK.get(), 2f, 0.6f);
            case 72 -> { sound(ChristmasRegistry.KRAMPUS_SLAM.get(), 2.5f, 0.7f); sound(ChristmasRegistry.KRAMPUS_BELLS.get(), 2f, 0.6f); ground(position(), 3.5); snow(at(0, 0, 6), 160, 2.5); }
            case 86 -> { sound(ChristmasRegistry.KRAMPUS_BURST.get(), 1f, 1.4f); snow(at(0, 10, 16), 14, 0.4); }
            case 94 -> sound(ChristmasRegistry.RUDOLPH_CHIME.get(), 3f, 0.7f);
            case 112 -> sound(ChristmasRegistry.RUDOLPH_CHIME.get(), 3f, 1f);
            case 126 -> sound(ChristmasRegistry.CANE_SWEET.get(), 0.6f, 1f);
            default -> {}
        }
    }

    /** onde a bengala finca (e onde o premio aparece) */
    public Vec3 prize() { return at(19, 10, 5); }

    private void reallyDie() {
        ending = true;
        ServerLevel sl = (ServerLevel) level();
        Vec3 p = prize();
        ItemEntity cane = new ItemEntity(sl, p.x, p.y, p.z, ChristmasRegistry.CANDY_CANE.get().getDefaultInstance(), 0, 0, 0);
        cane.setGlowingTag(true);
        cane.setUnlimitedLifetime();
        cane.setInvulnerable(true);
        sl.addFreshEntity(cane);
        for (ServerPlayer sp : sl.players()) if (sp.distanceToSqr(this) < 48 * 48) Missions.award(sp, Secrets.KRAMPUS);
        snow(at(0, 4, 6), 200, 2.5);
        sound(ChristmasRegistry.KRAMPUS_BURST.get(), 2f, 0.8f);
        if (killer != null && killer.getEntity() instanceof Player) lastHurtByPlayerTime = 100;   // a cena dura mais que o prazo do jogo para dar XP
        setHealth(0);
        super.die(killer == null ? damageSources().generic() : killer);
    }

    @Override
    protected void tickDeath() {   // sem o tombo vermelho do jogo: ele ja virou um monte de neve
        if (!level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    // ================================================================== cliente: animacao e particulas

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> k) {
        super.onSyncedDataUpdated(k);
        if (!ACT.equals(k) || !level().isClientSide) return;
        prevAct = act; prevAge = actAge;
        act = currentAct();
        int late = (int) level().getGameTime() - entityData.get(SINCE);
        actAge = tickCount < 5 && late > 5 ? late : 0;   // quem chegou no meio pega a animacao andando
    }

    private void clientTick() {
        actAge++; prevAge++;
        walkedO = walked;
        Vec3 f = Vec3.directionFromRotation(0, yBodyRot);
        walked += (float) ((getX() - xo) * f.x + (getZ() - zo) * f.z);
        if (tickCount > breathAt + 32) breathAt = tickCount + 160 + random.nextInt(140);   // bafo gelado de vez em quando
        int t = actAge;
        if (act == Act.ROAR && t == 12 || act == Act.DRAW && t == 8 || act == Act.ARRIVAL && t == 141) breathAt = tickCount;   // rugido solta bafo
        if (act == Act.ARRIVAL && t < 116) {   // a neve gira em volta do boneco ate cobrir tudo
            double k = Mth.clamp((t - 24) / 60.0, 0, 1);
            for (int i = 0; i < 2 + 26 * k && t < 90; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = 3.2 - 1.6 * k + random.nextDouble() * 1.2, y = random.nextDouble() * 4;
                level().addParticle(ParticleTypes.SNOWFLAKE, getX() + Math.cos(a) * r, getY() + y, getZ() + Math.sin(a) * r, -Math.sin(a) * 0.28 * k, 0.03, Math.cos(a) * 0.28 * k);
            }
            return;
        }
        if (act == Act.DEATH && t > 92 && t < 140) {   // a luz vermelha do Rudolph sobe para o ceu
            double k = (t - 92) / 38.0, y = 0.8 + k * k * 16, a = t * 0.35;
            Vec3 c = at(0, 6, 0);
            for (int i = 0; i < 6; i++)
                level().addParticle(new DustParticleOptions(new Vector3f(1f, 0.15f, 0.1f), 1.6f), true, c.x + random.nextGaussian() * 0.12, c.y + y + random.nextGaussian() * 0.12, c.z + random.nextGaussian() * 0.12, 0, 0, 0);
            for (int s = 0; s < 2; s++)
                level().addParticle(ParticleTypes.END_ROD, true, c.x + Math.cos(a + s * Math.PI) * 0.5, c.y + y, c.z + Math.sin(a + s * Math.PI) * 0.5, 0, 0.02, 0);
        }
        if (act == Act.DEATH && t > 128 && random.nextInt(2) == 0) { Vec3 p = prize(); level().addParticle(ParticleTypes.END_ROD, p.x + random.nextGaussian() * 0.3, p.y + random.nextDouble(), p.z + random.nextGaussian() * 0.3, 0, 0.02, 0); }
        if (act != Act.DEATH || t < 90) {   // nevasca em volta dele
            for (int i = 0; i < 5; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * 12;
                level().addParticle(ParticleTypes.SNOWFLAKE, getX() + Math.cos(a) * r, getY() + 3 + random.nextDouble() * 6, getZ() + Math.sin(a) * r, 0.05, -0.12, 0.03);
            }
        }
    }

    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(5, 4, 5); }

    // ================================================================== sons e arquivo do mundo

    @Override protected SoundEvent getAmbientSound() { return currentAct() == Act.NONE ? ChristmasRegistry.KRAMPUS_AMBIENT.get() : null; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return ChristmasRegistry.KRAMPUS_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return null; }
    @Override protected void playStepSound(BlockPos p, BlockState s) { playSound(ChristmasRegistry.KRAMPUS_STEP.get(), 0.8f, 0.8f + random.nextFloat() * 0.15f); }
    @Override protected float nextStep() { return moveDist + 2.3f; }   // meio ciclo do andar: um som por mao
    @Override protected float getSoundVolume() { return 2f; }

    @Override
    public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putBoolean("Cane", hasCane());
        n.putInt("Crowd", crowd);
        Act a = currentAct();
        if (a == Act.ARRIVAL || a == Act.DEATH || a == Act.DRAW) n.putString("Act", a.name());   // saiu no meio: recomeca essa parte
    }

    @Override
    public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        entityData.set(CANE, n.getBoolean("Cane"));
        crowd = Math.max(1, n.getInt("Crowd"));
        for (Act a : ACTS) if (a.name().equals(n.getString("Act")) && a != Act.NONE) start(a);
    }
}
