package com.bino.binoschristmas.reindeer;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// Rena. Animal de manada com personalidade (coragem e curiosidade), fome, sono, alerta antes de fugir, migracao,
// confianca nos jogadores que a alimentam, domesticacao com cenoura, cria que segue a mae e galhada que cresce com a idade.
// Variante rarissima: Rudolph (nariz vermelho que ilumina, lidera manadas, cena de descoberta).
// A IA esta em ReindeerGoals. Os estados (pastando, cavando, deitada...) vao para o cliente em STATE para as animacoes.
public class ReindeerEntity extends Animal {
    // ------------------------------------------------------------------ estados (animacao)
    public static final int IDLE = 0, GRAZE = 1, DIG = 2, REST = 3, ALERT = 4, NUZZLE = 5, SPAR = 6, SHAKE = 7, DISCOVERY = 8;

    public static final TagKey<EntityType<?>> PREDATORS = TagKey.create(Registries.ENTITY_TYPE, BinosChristmas.id("reindeer_predators"));
    public static final TagKey<net.minecraft.world.level.block.Block> FORAGE = TagKey.create(Registries.BLOCK, BinosChristmas.id("reindeer_forage"));
    public static final TagKey<net.minecraft.world.level.block.Block> SPAWNABLE_ON = TagKey.create(Registries.BLOCK, BinosChristmas.id("reindeer_spawnable_on"));

    public static final int RUDOLPH_CHANCE = 150, RUDOLPH_CHANCE_CH4 = 30;
    static final String PERSISTED = "PlayerPersisted";   // parte dos dados do jogador que a NeoForge guarda mesmo depois de morrer   // 1 em 150 manadas tem um Rudolph

    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DNA = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> AGE_DAYS = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.INT);   // dias de adulta (-1 = filhote)
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> FOLLOW = SynchedEntityData.defineId(ReindeerEntity.class, EntityDataSerializers.BOOLEAN);

    // ------------------------------------------------------------------ servidor
    final Map<UUID, Integer> trust = new HashMap<>();      // confianca por jogador (3 = familiarizada)
    private final Map<UUID, Integer> habit = new HashMap<>();      // tempo perto sem assustar (acostuma sozinha ate 2)
    private final Map<Integer, Double> lastDist = new HashMap<>(); // distancia da ultima checagem (velocidade de aproximacao)
    UUID herdId;
    boolean migrating;
    BlockPos migrateTarget;
    boolean migrateSearched;
    UUID motherId;
    int hunger = 100;              // 0 = faminta, 100 = cheia
    long adultTicks;
    // perigo
    @Nullable LivingEntity threat;
    Vec3 threatPos;
    int alertTicks, panicTicks, panicDelay;
    Vec3 panicFrom, pendingPanic;
    int calmCooldown;
    int busyTicks;                 // parada fazendo algo com outra rena (carinho, briga de galhada)
    @Nullable ReindeerEntity busyWith;
    int restCooldown, socialCooldown, curiousCooldown;
    int wetTicks;
    static final int DISCOVERY_TICKS = 190;   // a cena do Blender (MAX_TICKS em exportar_cena.py) + 10 de folga
    int discoveryTicks;
    public float sceneGlow = -1;   // cliente: brilho do nariz durante a cena de descoberta (-1 = fora da cena)
    boolean foodSearchFailed;
    private BlockPos lightPos;
    private ReindeerEntity leaderCache;
    private int leaderAge;

    // ------------------------------------------------------------------ cliente (animacoes)
    public final AnimationState idleAnim = new AnimationState(), headDown = new AnimationState(), headUp = new AnimationState(),
            chew = new AnimationState(), paw = new AnimationState(), lieDown = new AnimationState(), breathe = new AnimationState(),
            standUp = new AnimationState(), alertIn = new AnimationState(), alertLook = new AnimationState(), alertOut = new AnimationState(),
            shake = new AnimationState(), nuzzle = new AnimationState(), spar = new AnimationState(), discovery = new AnimationState(),
            toss = new AnimationState(), stomp = new AnimationState(), look = new AnimationState(), takeoff = new AnimationState(), fly = new AnimationState(), hover = new AnimationState();
    // cliente (23/12): distancia andada (o casco no chao nao escorrega) e misturas suaves, com o valor do tick anterior (O):
    // gait 0 = passo, 1 = trote, 2 = galope; air = quanto do voo ja entrou; hovering = pairando (1) ou galopando no ar (0)
    public float walked = 1000, walkedO = 1000,   // comeca longe do 0: andando para tras nao pode ficar negativo
             gait, gaitO, air, airO, hovering, hoveringO;
    public boolean hitchRunning;   // cliente: o treno esta rapido (pernas correndo)
    public boolean hitchFlying;    // cliente: o treno esta voando
    private int fidget = 60, takeoffEnd;
    private int shownState = IDLE;
    private int breathTimer = 40;

    public ReindeerEntity(EntityType<? extends ReindeerEntity> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0f);   // boas nadadoras: atravessam rios e lagos
        setPathfindingMalus(PathType.POWDER_SNOW, -1f);
        breathTimer = 20 + random.nextInt(60);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, 18).add(Attributes.MOVEMENT_SPEED, 0.21)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VARIANT, 0);
        b.define(DNA, 0);
        b.define(STATE, IDLE);
        b.define(RUNNING, false);
        b.define(AGE_DAYS, -1);
        b.define(OWNER, Optional.empty());
        b.define(FOLLOW, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new ReindeerGoals.Panic(this));
        goalSelector.addGoal(2, new ReindeerGoals.Busy(this));
        goalSelector.addGoal(2, new ReindeerGoals.Alert(this));
        goalSelector.addGoal(3, new ReindeerGoals.Shake(this));
        goalSelector.addGoal(4, new BreedGoal(this, 1.0));
        goalSelector.addGoal(5, new ReindeerGoals.Tempt(this));
        goalSelector.addGoal(6, new ReindeerGoals.FollowOwner(this));
        goalSelector.addGoal(7, new ReindeerGoals.FollowMother(this));
        goalSelector.addGoal(8, new FollowParentGoal(this, 1.15));
        goalSelector.addGoal(9, new ReindeerGoals.Migrate(this));
        goalSelector.addGoal(10, new ReindeerGoals.Herd(this));
        goalSelector.addGoal(11, new ReindeerGoals.Graze(this));
        goalSelector.addGoal(11, new ReindeerGoals.DigSnow(this));
        goalSelector.addGoal(12, new ReindeerGoals.Rest(this));
        goalSelector.addGoal(13, new ReindeerGoals.Social(this));
        goalSelector.addGoal(14, new ReindeerGoals.Curious(this));
        goalSelector.addGoal(15, new ReindeerGoals.Wander(this));
        goalSelector.addGoal(16, new LookAtPlayerGoal(this, Player.class, 10f, 0.02f));
        goalSelector.addGoal(17, new RandomLookAroundGoal(this));
    }

    // ------------------------------------------------------------------ jeito de ser (DNA)
    // bits: 0 macho | 1-3 coragem | 4-6 curiosidade | 7-9 tamanho da galhada | 10-11 pelagem
    public int dna() { return entityData.get(DNA); }
    public boolean male() { return (dna() & 1) != 0; }
    public float bravery() { return isRudolph() ? 0.95f : ((dna() >> 1) & 7) / 7f; }
    public float curiosity() { return ((dna() >> 4) & 7) / 7f; }
    public float antlerScale() { return 0.85f + ((dna() >> 7) & 7) / 7f * 0.3f; }
    public int coat() { return Math.min(2, (dna() >> 10) & 3); }
    public static int randomDna(RandomSource r) { return r.nextInt(1 << 12); }

    // (23/12) creeper carregado matou o Rudolph: cai o cranio, como as cabecas do jogo (e o que chama o Krampus)
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, net.minecraft.world.damagesource.DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (isRudolph() && source.getEntity() instanceof net.minecraft.world.entity.monster.Creeper c && c.canDropMobsSkull()) {
            c.increaseDroppedSkulls();
            spawnAtLocation(ChristmasRegistry.RUDOLPH_SKULL_ITEM.get());
        }
    }

    public boolean isRudolph() { return entityData.get(VARIANT) == 1; }
    public void setRudolph(boolean b) { entityData.set(VARIANT, b ? 1 : 0); }
    public int state() { return entityData.get(STATE); }
    void setState(int s) { entityData.set(STATE, s); }
    public boolean running() { return entityData.get(RUNNING); }
    // idade: 0 filhote, 1 jovem (1o dia adulta), 2 adulta, 3 velha (3+ dias). A galhada acompanha (femeas param na 2)
    public int ageDays() { return entityData.get(AGE_DAYS); }
    public void setAgeDays(int d) { entityData.set(AGE_DAYS, d); }   // (16/12) usado pela cena da noite de Natal (renas velhas)
    public int ageStage() { int d = ageDays(); return isBaby() || d < 0 ? 0 : d < 1 ? 1 : d < 3 ? 2 : 3; }
    public int antlerStage() { return male() ? ageStage() : Math.min(ageStage(), 2); }
    public boolean hitched() { return getVehicle() instanceof SleighEntity; }

    public Optional<UUID> owner() { return entityData.get(OWNER); }
    public boolean isTamed() { return owner().isPresent(); }
    public boolean isOwnedBy(Player p) { return owner().map(p.getUUID()::equals).orElse(false); }
    public boolean follows() { return entityData.get(FOLLOW); }
    @Nullable public Player ownerPlayer() { return owner().map(level()::getPlayerByUUID).orElse(null); }

    // confianca de cada jogador: fica no servidor; cada jogador recebe so a dele (para o painel do Alt)
    void setTrust(Player p, int v) {
        trust.put(p.getUUID(), v);
        sendTrust(p);
    }

    void sendTrust(Player p) {
        if (p instanceof ServerPlayer sp) PacketDistributor.sendToPlayer(sp, new com.bino.binoschristmas.cane.ChristmasPayloads.TrustSync(getId(), trustOf(p)));
    }

    public int clientTrust = 0;   // cliente: a confianca do jogador local nesta rena

    public int trustOf(Player p) { return isOwnedBy(p) ? 10 : trust.getOrDefault(p.getUUID(), 0); }
    public boolean familiarWith(Player p) { return trustOf(p) >= 3; }

    public boolean coldHere() {
        BlockPos p = blockPosition();
        Holder<Biome> b = level().getBiome(p);
        return b.value().coldEnoughToSnow(p) || b.is(Tags.Biomes.IS_SNOWY) || b.is(Tags.Biomes.IS_COLD_OVERWORLD);
    }

    public boolean hungry() { return hunger < 55; }
    void eat(int amount) { hunger = Math.min(100, hunger + amount); }

    // ------------------------------------------------------------------ manada

    List<ReindeerEntity> herd(double r) {
        return level().getEntitiesOfClass(ReindeerEntity.class, getBoundingBox().inflate(r, 6, r),
                o -> o != this && o.isAlive() && !o.hitched() && (herdId == null || herdId.equals(o.herdId)));
    }

    // lider da manada: o Rudolph, senao a mais corajosa adulta (empate: UUID). Recalcula a cada 2 s
    ReindeerEntity leader() {
        if (leaderCache != null && leaderCache.isAlive() && tickCount - leaderAge < 40 && leaderCache.distanceToSqr(this) < 40 * 40) return leaderCache;
        ReindeerEntity best = this;
        for (ReindeerEntity o : herd(32)) if (o.leaderScore() > best.leaderScore()) best = o;
        leaderCache = best;
        leaderAge = tickCount;
        return best;
    }

    double leaderScore() {
        if (isBaby() || isTamed()) return -1;
        return (isRudolph() ? 10 : 0) + bravery() + (male() ? 0.2 : 0) + (getUUID().getLeastSignificantBits() & 0xff) / 2560.0;
    }

    boolean isLeader() { return leader() == this; }

    // ------------------------------------------------------------------ perigo

    boolean isPredator(LivingEntity e) {
        if (e instanceof Wolf w && w.isTame() && !w.isAngry()) return false;
        return e.getType().is(PREDATORS) || e instanceof Enemy && distanceToSqr(e) < 64;
    }

    // percebe jogadores e predadores; fica alerta antes de fugir
    private void awareness() {
        if (hitched() || discoveryTicks > 0) return;
        boolean night = level().isNight();
        double detect = (night ? 14 : 20) * (1.15 - bravery() * 0.35);
        LivingEntity best = null;
        double bestScore = 0;
        boolean flee = false;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(detect, 6, detect),
                x -> x != this && x.isAlive() && !(x instanceof ReindeerEntity))) {
            double d = Math.sqrt(distanceToSqr(e));
            Double prev = lastDist.put(e.getId(), d);
            double closing = prev == null ? 0 : (prev - d) / 4.0;   // blocos por tick que ele se aproximou
            double score;
            boolean runAway;
            if (e instanceof Player p) {
                if (p.isCreative() || p.isSpectator() || isOwnedBy(p)) continue;
                int t = trustOf(p);
                boolean hat = com.bino.binoschristmas.hat.SantaHatItem.wearing(p);   // de toca de Natal assusta bem menos
                double r = detect * (p.isShiftKeyDown() ? 0.5 : 1) * (t >= 3 ? 0.3 : 1 - t * 0.15) * (hat ? 0.5 : 1);
                if (d > r) continue;
                boolean fast = closing > 0.17 || p.isSprinting() && closing > 0.04;
                double fleeR = (t >= 3 ? 2.5 : 7) * (1.25 - bravery() * 0.55) * (hat ? 0.5 : 1);
                runAway = d < fleeR && (fast || t < 3 && !p.isShiftKeyDown() && !hat) || fast && d < r * 0.6;
                score = (r - d) / r + (fast ? 1 : 0);
            } else if (isPredator(e)) {
                double fleeR = 11 * (1.2 - bravery() * 0.4);
                runAway = d < fleeR || closing > 0.15;
                score = 1.5 + (detect - d) / detect;
            } else continue;
            if (score > bestScore) { bestScore = score; best = e; flee = runAway; }
        }
        if (lastDist.size() > 32) lastDist.clear();
        if (best == null) {
            threat = null;
            return;
        }
        threat = best;
        threatPos = best.position();
        if (flee) {
            panic(best.position(), true);
        } else if (alertTicks <= 0 && panicTicks <= 0 && calmCooldown <= 0) {
            alertTicks = 25 + (int) (bravery() * 45) + random.nextInt(15);
            // as do lado tambem levantam a cabeca (umas mais rapido que as outras)
            for (ReindeerEntity o : herd(12)) if (o.alertTicks <= 0 && o.panicTicks <= 0 && random.nextFloat() < 0.7f) {
                o.alertTicks = 15 + random.nextInt(30);
                o.threatPos = threatPos;
            }
        }
    }

    // foge de "from". group = avisa a manada (cada uma reage num tempo diferente)
    public void panic(Vec3 from, boolean group) {
        if (hitched() || isTamed() && from == null) return;
        panicFrom = from == null ? position() : from;
        panicTicks = Math.max(panicTicks, 60 + random.nextInt(50));
        alertTicks = 0;
        busyTicks = 0;
        if (!group) return;
        for (ReindeerEntity o : herd(14)) {
            if (o.panicTicks > 0 || o.panicDelay > 0) continue;
            if (o.isTamed() && o.bravery() > 0.6f) continue;   // domesticadas corajosas nem ligam
            o.pendingPanic = panicFrom;
            o.panicDelay = 2 + random.nextInt(8) + (int) (o.distanceTo(this) * 0.8);
        }
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        boolean r = super.hurt(src, amount);
        if (r && !level().isClientSide) {
            Entity at = src.getEntity();
            panic(at != null ? at.position() : position(), true);
            if (at instanceof Player p && !isOwnedBy(p)) setTrust(p, Math.max(0, trust.getOrDefault(p.getUUID(), 0) - 3));
        }
        return r;
    }

    // ------------------------------------------------------------------ tick

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 4 == 0) awareness();
        if (alertTicks > 0) alertTicks--;
        if (panicTicks > 0 && --panicTicks == 0) calmCooldown = 60;
        if (calmCooldown > 0) calmCooldown--;
        if (panicDelay > 0 && --panicDelay == 0 && pendingPanic != null) { panic(pendingPanic, false); pendingPanic = null; }
        if (busyTicks > 0 && state() == SPAR && busyWith != null) sparTick(SPAR_TICKS - busyTicks);
        if (busyTicks > 0 && --busyTicks == 0) { busyWith = null; if (state() == NUZZLE || state() == SPAR) setState(IDLE); }
        if (restCooldown > 0) restCooldown--;
        if (socialCooldown > 0) socialCooldown--;
        if (curiousCooldown > 0) curiousCooldown--;
        if (tickCount % (level().isNight() ? 30 : 15) == 0 && hunger > 0) hunger--;

        entityData.set(RUNNING, !getNavigation().isDone() && getMoveControl().getSpeedModifier() >= 1.4);

        if (isInWater()) wetTicks++;

        // galhada cresce com a idade (filhote sem galhada)
        if (!isBaby()) adultTicks++;
        int days = isBaby() ? -1 : (int) (adultTicks / 24000);
        if (days != ageDays()) entityData.set(AGE_DAYS, days);

        // manada: quem esta sozinha adota a manada de quem estiver perto
        if (tickCount % 100 == 7) {
            if (herdId == null) {
                List<ReindeerEntity> near = level().getEntitiesOfClass(ReindeerEntity.class, getBoundingBox().inflate(16), o -> o != this && o.herdId != null);
                herdId = near.isEmpty() ? UUID.randomUUID() : near.get(0).herdId;
            } else if (!isRudolph() && random.nextInt(40) == 0) {
                // outras renas seguem o Rudolph naturalmente
                for (ReindeerEntity o : level().getEntitiesOfClass(ReindeerEntity.class, getBoundingBox().inflate(20), ReindeerEntity::isRudolph))
                    if (o.herdId != null && !o.herdId.equals(herdId)) { herdId = o.herdId; migrating = o.migrating; migrateTarget = o.migrateTarget; break; }
            }
        }
        habituate();
        if (isRudolph()) rudolphServer();
        if (discoveryTicks > 0 && --discoveryTicks == 0 && state() == DISCOVERY) setState(IDLE);
    }

    // jogador que fica perto sem assustar vira conhecido (ate confianca 2; o resto so com cenoura)
    private void habituate() {
        if (tickCount % 100 != 0) return;
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(10))) {
            if (p.isSprinting() || p.isSpectator() || threat == p) continue;
            int h = habit.merge(p.getUUID(), com.bino.binoschristmas.hat.SantaHatItem.wearing(p) ? 2 : 1, Integer::sum);
            if (h >= 12) {
                habit.put(p.getUUID(), 0);
                int t = trust.getOrDefault(p.getUUID(), 0);
                if (t < 2) setTrust(p, t + 1);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) clientTick();
        else if (wetTicks > 40 && onGround() && !isInWater() && !hitched()) {   // saiu da agua: chacoalha
            wetTicks = 0;
            if (panicTicks <= 0) { busyTicks = 20; setState(SHAKE); }
            ((ServerLevel) level()).sendParticles(ParticleTypes.SPLASH, getX(), getY() + getBbHeight() * 0.7, getZ(), 30, 0.5, 0.3, 0.5, 0.2);
        } else if (!isInWater() && onGround()) wetTicks = Math.max(0, wetTicks - 1);
        if (!level().isClientSide && state() == SHAKE && busyTicks <= 0) setState(IDLE);
    }

    // ------------------------------------------------------------------ Rudolph

    private void rudolphServer() {
        // luz do nariz: um bloco de luz invisivel que acompanha a cabeca
        if (tickCount % 2 == 0) {
            float yaw = yHeadRot * Mth.DEG_TO_RAD;
            double s = getScale() * (isBaby() ? 0.55 : 1);
            BlockPos p = BlockPos.containing(getX() - Mth.sin(yaw) * 1.0 * s, getY() + 1.6 * s, getZ() + Mth.cos(yaw) * 1.0 * s);
            int lvl = discoveryTicks > 0 ? 15 : level().isNight() ? 13 : (level().isRaining() && coldHere()) ? 15 : 9;
            placeLight(p, lvl);
        }
        // primeira vez que um jogador ve um Rudolph: cena de descoberta
        if (tickCount % 10 == 0 && discoveryTicks <= 0 && !hitched()) {
            for (Player pl : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(28))) {
                if (!(pl instanceof ServerPlayer sp) || sp.isSpectator()) continue;
                CompoundTag data = sp.getPersistentData().getCompound(PERSISTED);
                if (data.getBoolean("binoschristmas_met_rudolph") || !sp.hasLineOfSight(this)) continue;
                data.putBoolean("binoschristmas_met_rudolph", true);
                sp.getPersistentData().put(PERSISTED, data);
                PacketDistributor.sendToPlayer(sp, new com.bino.binoschristmas.cane.ChristmasPayloads.RudolphSeen(getId()));
                discoveryTicks = DISCOVERY_TICKS;
                panicTicks = 0;
                alertTicks = 0;
                getNavigation().stop();
                setState(DISCOVERY);
                getLookControl().setLookAt(sp, 30, 30);
                level().playSound(null, getX(), getY(), getZ(), ChristmasRegistry.RUDOLPH_CHIME.get(), SoundSource.NEUTRAL, 1.2f, 1f);
                break;
            }
        }
    }

    private void placeLight(BlockPos p, int lvl) {
        if (p.equals(lightPos) && level().getBlockState(p).is(Blocks.LIGHT) && level().getBlockState(p).getValue(LightBlock.LEVEL) == lvl) return;
        clearLight();
        BlockState here = level().getBlockState(p);
        boolean water = here.is(Blocks.WATER) && here.getFluidState().isSource();
        if (!here.isAir() && !water) return;
        level().setBlock(p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lvl).setValue(BlockStateProperties.WATERLOGGED, water), 3);
        lightPos = p;
    }

    private void clearLight() {
        if (lightPos == null || level().isClientSide) return;
        BlockState s = level().getBlockState(lightPos);
        if (s.is(Blocks.LIGHT)) level().setBlock(lightPos, s.getValue(BlockStateProperties.WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        lightPos = null;
    }

    @Override
    public void remove(RemovalReason reason) {
        clearLight();
        super.remove(reason);
    }

    static final int SPAR_TICKS = 80;   // duracao da animacao "spar"

    // briga de machos (t em ticks da animacao): sons e neve nas batidas, e um empurra o outro
    private void sparTick(int t) {
        Vec3 to = busyWith.position().subtract(position()).multiply(1, 0, 1);
        double d = to.length();
        if (d < 0.01) return;
        to = to.scale(1 / d);
        boolean first = getId() < busyWith.getId();   // o que e dos dois juntos so acontece uma vez
        if (t < 20 && d < 3.1) setDeltaMovement(getDeltaMovement().add(to.scale(-0.05)));   // recua para caber a galhada
        if (t >= 28 && t < 44) setDeltaMovement(getDeltaMovement().add(to.scale(first ? 0.03 : -0.03)));
        if (t >= 57 && t < 66) setDeltaMovement(getDeltaMovement().add(to.scale(first ? -0.04 : 0.04)));
        if (t == (first ? 3 : 9)) playSound(ChristmasRegistry.REINDEER_RUT.get(), 1.4f, 0.9f + random.nextFloat() * 0.15f);
        if (t == (first ? 70 : 68)) playSound(ChristmasRegistry.REINDEER_SNORT.get(), 1f, 0.75f + random.nextFloat() * 0.1f);
        if (first && (t == 26 || t == 55 || t == 64)) {
            Vec3 m = position().lerp(busyWith.position(), 0.5);
            ServerLevel sl = (ServerLevel) level();
            sl.playSound(null, m.x, m.y + 1, m.z, ChristmasRegistry.REINDEER_CLASH.get(), SoundSource.NEUTRAL, t == 55 ? 1.6f : t == 26 ? 1.2f : 0.8f, 0.92f + random.nextFloat() * 0.16f);
            sl.sendParticles(ParticleTypes.CRIT, m.x, m.y + 1, m.z, t == 55 ? 14 : 7, 0.2, 0.2, 0.2, 0.25);
            for (ReindeerEntity r : List.of(this, busyWith))
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, r.getBlockStateOn()), r.getX(), r.getY() + 0.1, r.getZ(), 14, 0.4, 0.05, 0.4, 0.15);
        }
    }

    // ------------------------------------------------------------------ cliente

    private void clientTick() {
        int s = state();
        if (s != shownState) {
            if (shownState == DIG && s == GRAZE) { paw.stop(); chew.start(tickCount); }   // achou a comida: a cabeca ja esta embaixo
            else { leave(shownState); enter(s); }
            shownState = s;
        }
        if (s == SPAR) yBodyRot = Mth.approachDegrees(yBodyRot, yHeadRot, 15);   // de frente um para o outro
        idleAnim.animateWhen(s == IDLE && !isInWater(), tickCount);   // some aos poucos andando (peso no ReindeerModel)
        SleighEntity sleigh = getVehicle() instanceof SleighEntity sl ? sl : null;
        Vec3 moved = new Vec3(getX() - xo, 0, getZ() - zo);
        // empurrada para tras (na briga) as pernas andam ao contrario
        gaitClient(sleigh != null ? sleigh.visualSpeed() : moved.length() * (moved.dot(Vec3.directionFromRotation(0, yBodyRot)) < 0 ? -1 : 1));
        if (sleigh != null) hitchedClient(sleigh);
        else { hitchRunning = hitchFlying = false; takeoff.stop(); }
        airO = air;
        air = Mth.clamp(air + (hitchFlying && (!takeoff.isStarted() || tickCount >= takeoffEnd - 8) ? 0.125f : -0.125f), 0f, 1f);
        if (air == 0 && !hitchFlying) { fly.stop(); hover.stop(); }
        clientFx();
    }

    // tamanho desenhado (o mesmo do ReindeerRenderer): filhote da mais passos para andar o mesmo tanto
    public float size() { return isBaby() ? 0.55f : male() ? 1.04f : 0.96f; }

    // passo, trote ou galope pela velocidade em relacao ao tamanho; com folga para nao ficar trocando
    private void gaitClient(double v) {
        walkedO = walked; gaitO = gait;
        walked += (float) (v / size());
        int target = running() || hitchRunning ? 2 : v / size() > (gait > 0.5f ? 0.11 : 0.13) ? 1 : 0;
        gait += Mth.clamp(target - gait, -0.15f, 0.15f);
    }

    // (14/12) defasagem propria de cada rena (0-39 ticks), fixa: vem do UUID
    public int phaseTicks() { return Math.floorMod(getUUID().hashCode(), 40); }

    // atrelada ao treno: anda/corre conforme a velocidade, decola e voa com ele, e parada fica inquieta
    private void hitchedClient(SleighEntity sl) {
        double v = sl.visualSpeed();
        boolean flying = sl.flying();
        walkAnimation.update(flying ? 0f : (float) Math.min(1, v * 4), 0.4f);
        hitchRunning = v > 0.2;
        if (flying && !hitchFlying) { takeoff.start(tickCount); takeoffEnd = tickCount + 20; }   // decolando
        if (!flying && hitchFlying) takeoff.stop();
        hitchFlying = flying;
        hoveringO = hovering;
        if (flying) {
            // (04/12) parado no ar: paira (remando devagar); andando: galopa no ar. Com folga para nao ficar trocando
            // (23/12) os dois tocam juntos durante o voo e so o peso muda (ReindeerModel), sem tranco na troca
            boolean still = sl.speed3d() < (hovering > 0.5f ? 0.09 : 0.05);
            hovering = Mth.clamp(hovering + (still ? 0.1f : -0.1f), 0f, 1f);
            // (14/12) cada rena comeca o ciclo num ponto diferente: a parelha nao bate as pernas junto
            fly.startIfStopped(tickCount - phaseTicks());
            hover.startIfStopped(tickCount - phaseTicks());
        }
        if (takeoff.isStarted() && tickCount >= takeoffEnd) takeoff.stop();
        // parada: mexe a cabeca, bate a pata, olha em volta (cada uma no seu tempo)
        if (v < 0.02 && !flying && --fidget <= 0) {
            fidget = 50 + random.nextInt(150);
            int pick = random.nextInt(10);
            if (pick < 3) toss.start(tickCount);
            else if (pick < 5) stomp.start(tickCount);
            else if (pick < 8) look.start(tickCount);
            else if (random.nextBoolean()) level().playLocalSound(getX(), getY(), getZ(), ChristmasRegistry.REINDEER_AMBIENT.get(), SoundSource.NEUTRAL, 0.5f, 0.9f + random.nextFloat() * 0.2f, false);
        }
    }

    // painel "olhando para" do Bino's Vanilla+ (Alt): o Vanilla+ chama este metodo por reflexao, se existir
    public List<Component> binosLookAtLines(Player viewer) {
        List<Component> l = new java.util.ArrayList<>();
        if (isRudolph()) l.add(Component.translatable("lookat.binoschristmas.rudolph").withStyle(net.minecraft.ChatFormatting.RED));
        l.add(Component.translatable(male() ? "lookat.binoschristmas.male" : "lookat.binoschristmas.female")
                .append(" · ").append(Component.translatable("lookat.binoschristmas.age" + ageStage(), Math.max(0, ageDays())))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        if (isTamed()) {
            boolean mine = isOwnedBy(viewer);
            l.add(Component.translatable(mine ? "lookat.binoschristmas.tamed_mine" : "lookat.binoschristmas.tamed_other").withStyle(net.minecraft.ChatFormatting.GREEN));
            if (mine) l.add(Component.translatable(follows() ? "lookat.binoschristmas.following" : "lookat.binoschristmas.roaming").withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            int t = Math.min(5, clientTrust);
            String stars = "\u2605".repeat(t) + "\u2606".repeat(5 - t);
            l.add(Component.translatable("lookat.binoschristmas.trust", stars,
                    Component.translatable("lookat.binoschristmas.trust" + (t >= 3 ? "_familiar" : t > 0 ? "_wary" : "_wild")))
                    .withStyle(t >= 3 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.YELLOW));
        }
        String brave = bravery() > 0.7f ? "brave" : bravery() < 0.3f ? "skittish" : "calm";
        String cur = curiosity() > 0.6f ? "curious" : curiosity() < 0.3f ? "shy" : null;
        var pers = Component.translatable("lookat.binoschristmas.p_" + brave);
        if (cur != null) pers = pers.append(", ").append(Component.translatable("lookat.binoschristmas.p_" + cur));
        l.add(Component.translatable("lookat.binoschristmas.personality", pers).withStyle(net.minecraft.ChatFormatting.GRAY));
        String doing = switch (state()) {
            case GRAZE -> "grazing"; case DIG -> "digging"; case REST -> "resting"; case ALERT -> "alert";
            case NUZZLE -> "nuzzling"; case SPAR -> "sparring"; default -> hitched() ? "hitched" : running() ? "running" : null;
        };
        if (doing != null) l.add(Component.translatable("lookat.binoschristmas.state_" + doing).withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
        return l;
    }

    private void leave(int s) {
        switch (s) {
            case GRAZE -> { headDown.stop(); chew.stop(); headUp.start(tickCount); }
            case DIG -> { headDown.stop(); paw.stop(); headUp.start(tickCount); }
            case REST -> { lieDown.stop(); breathe.stop(); standUp.start(tickCount); }
            case ALERT -> { alertIn.stop(); alertLook.stop(); alertOut.start(tickCount); }
            case SHAKE -> shake.stop();
            case NUZZLE -> nuzzle.stop();
            case SPAR -> spar.stop();
            case DISCOVERY -> discovery.stop();
            default -> { }
        }
    }

    private void enter(int s) {
        switch (s) {
            case GRAZE -> { headUp.stop(); headDown.start(tickCount); chew.start(tickCount); }
            case DIG -> { headUp.stop(); headDown.start(tickCount); paw.start(tickCount); }
            case REST -> { standUp.stop(); lieDown.start(tickCount); breathe.start(tickCount); }
            case ALERT -> { alertOut.stop(); alertIn.start(tickCount); alertLook.start(tickCount); }
            case SHAKE -> shake.start(tickCount);
            case NUZZLE -> nuzzle.start(tickCount);
            case SPAR -> spar.start(tickCount);
            case DISCOVERY -> discovery.start(tickCount);
            default -> { }
        }
    }

    // ponta do focinho (vapor da respiracao, brilho do Rudolph)
    public Vec3 muzzle(float pt) {
        float yaw = Mth.rotLerp(pt, yHeadRotO, yHeadRot) * Mth.DEG_TO_RAD;
        double s = getScale() * (isBaby() ? 0.55 : 1);
        boolean down = state() == GRAZE || state() == DIG;
        boolean lying = state() == REST;
        double fwd = (down ? 0.8 : lying ? 1.28 : 1.25) * s, up = (down ? 0.1 : lying ? 0.8 : 1.45) * s;
        return getPosition(pt).add(-Mth.sin(yaw) * fwd, up, Mth.cos(yaw) * fwd);
    }

    private void clientFx() {
        if (sceneGlow >= 0) return;   // na cena, o vapor e o brilho sao dela
        // vapor da respiracao no frio (mais vezes correndo)
        if (--breathTimer <= 0) {
            breathTimer = running() ? 12 + random.nextInt(8) : 45 + random.nextInt(50);
            if (coldHere()) {
                Vec3 m = muzzle(1f);
                float yaw = yHeadRot * Mth.DEG_TO_RAD;
                for (int i = 0; i < 3 + random.nextInt(3); i++)
                    level().addParticle(ParticleTypes.CLOUD, m.x, m.y, m.z, -Mth.sin(yaw) * 0.03 + (random.nextDouble() - 0.5) * 0.01,
                            0.004, Mth.cos(yaw) * 0.03 + (random.nextDouble() - 0.5) * 0.01);
            }
        }
        if (isRudolph()) {
            Vec3 m = muzzle(1f);
            float glow = noseGlow(1f);
            if (random.nextFloat() < 0.15f + glow * 0.3f)
                level().addParticle(new DustParticleOptions(new Vector3f(1f, 0.12f, 0.1f), 0.6f + glow * 0.6f),
                        m.x + (random.nextDouble() - 0.5) * 0.2, m.y + (random.nextDouble() - 0.5) * 0.2, m.z + (random.nextDouble() - 0.5) * 0.2, 0, 0.01, 0);
            if (running() && random.nextFloat() < 0.6f) {   // rastro brilhante correndo
                level().addParticle(new DustParticleOptions(new Vector3f(1f, 0.25f, 0.2f), 1.2f), getRandomX(0.6), getY() + 0.3 + random.nextDouble() * 0.6, getRandomZ(0.6), 0, 0, 0);
                if (random.nextInt(4) == 0) level().addParticle(ParticleTypes.END_ROD, getRandomX(0.5), getY() + 0.5, getRandomZ(0.5), 0, 0.02, 0);
            }
        }
    }

    // brilho do nariz do Rudolph (0..1): mais forte a noite e na nevasca, pulsando
    public float noseGlow(float pt) {
        if (sceneGlow >= 0) return sceneGlow;
        float base = level().isNight() ? 0.85f : 0.55f;
        if (level().isRaining() && coldHere()) base = 1f;
        if (state() == DISCOVERY) base = 1f;
        return Mth.clamp(base + 0.12f * Mth.sin((tickCount + pt) * 0.15f), 0f, 1f);
    }

    // ------------------------------------------------------------------ interacao (cenoura: confianca, domesticar, cruzar)

    @Override
    public boolean isFood(ItemStack s) { return s.is(Items.CARROT) || s.is(Items.GOLDEN_CARROT); }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // dona agachada com a mao vazia: seguir / ficar
        if (stack.isEmpty() && player.isSecondaryUseActive() && isOwnedBy(player)) {
            if (!level().isClientSide) {
                entityData.set(FOLLOW, !follows());
                player.displayClientMessage(Component.translatable(follows() ? "message.binoschristmas.reindeer_follow" : "message.binoschristmas.reindeer_stay"), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isFood(stack) && !isTamed() && !isBaby()) {
            if (level().isClientSide) return InteractionResult.CONSUME;
            if (panicTicks > 0) return InteractionResult.PASS;   // assustada nao come na mao
            int t = trust.getOrDefault(player.getUUID(), 0) + (player.isShiftKeyDown() ? 2 : 1) + (stack.is(Items.GOLDEN_CARROT) ? 2 : 0)
                    + (com.bino.binoschristmas.hat.SantaHatItem.wearing(player) ? 1 : 0);
            setTrust(player, t);
            usePlayerItem(player, hand, stack);
            eat(25);
            alertTicks = 0;
            ServerLevel sl = (ServerLevel) level();
            if (t >= 5 && random.nextFloat() < (stack.is(Items.GOLDEN_CARROT) ? 0.8f : 0.4f)) {
                entityData.set(OWNER, Optional.of(player.getUUID()));
                entityData.set(FOLLOW, true);
                sendTrust(player);
                sl.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight(), getZ(), 7, 0.4, 0.3, 0.4, 0);
                player.displayClientMessage(Component.translatable("message.binoschristmas.reindeer_tamed"), true);
                if (player instanceof ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.REINDEER);   // missao
                playSound(SoundEvents.PLAYER_LEVELUP, 0.5f, 1.6f);
            } else {
                sl.sendParticles(t >= 3 ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER, getX(), getY() + getBbHeight(), getZ(), 3, 0.3, 0.2, 0.3, 0);
            }
            playSound(SoundEvents.GENERIC_EAT, 0.8f, 0.9f);
            return InteractionResult.CONSUME;
        }
        // cruzar: so domesticada (ou familiarizada com quem da a cenoura)
        if (isFood(stack) && !isBaby() && !isTamed() && !familiarWith(player)) return InteractionResult.PASS;
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canFallInLove() { return super.canFallInLove() && (isTamed() || !trust.isEmpty()); }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        ReindeerEntity kid = ChristmasRegistry.REINDEER.get().create(level);
        if (kid == null) return null;
        ReindeerEntity o = other instanceof ReindeerEntity r ? r : this;
        // cada traco vem de um dos pais (as vezes muda um pouco); o sexo e sorteado
        int d = random.nextInt(2);
        for (int[] f : new int[][]{{1, 3}, {4, 3}, {7, 3}, {10, 2}}) {
            int mask = (1 << f[1]) - 1;
            int v = ((random.nextBoolean() ? dna() : o.dna()) >> f[0]) & mask;
            if (random.nextInt(5) == 0) v = Mth.clamp(v + random.nextInt(3) - 1, 0, mask);
            d |= v << f[0];
        }
        kid.entityData.set(DNA, d);
        boolean rud = (isRudolph() || o.isRudolph()) ? random.nextInt(4) == 0 : random.nextInt(1000) == 0;
        kid.setRudolph(rud);
        kid.herdId = herdId;
        ReindeerEntity mom = male() ? o : this;
        kid.motherId = mom.getUUID();
        owner().or(o::owner).ifPresent(u -> { kid.entityData.set(OWNER, Optional.of(u)); kid.entityData.set(FOLLOW, false); });
        kid.trust.putAll(trust);
        return kid;
    }

    // ------------------------------------------------------------------ nascer no mundo (manadas e migracao)

    public static class HerdData extends AgeableMobGroupData {
        final UUID herd = UUID.randomUUID();
        boolean rudolphDone, migrating;
        int count;
        public HerdData() { super(0.35f); }   // 35% dos que nascem depois da primeira sao filhotes
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance diff, MobSpawnType type, @Nullable SpawnGroupData data) {
        HerdData h;
        if (data instanceof HerdData hd) h = hd;
        else {
            h = new HerdData();
            boolean natural = type == MobSpawnType.NATURAL || type == MobSpawnType.CHUNK_GENERATION;
            h.migrating = natural && !coldBiome(level.getBiome(blockPosition()));
        }
        entityData.set(DNA, randomDna(random));
        herdId = h.herd;
        migrating = h.migrating;
        if (!h.rudolphDone) {
            h.rudolphDone = true;
            // de toca de Natal por perto, o Rudolph aparece 3x mais
            Player near = level.getNearestPlayer(getX(), getY(), getZ(), 128, false);
            // (23/12) quem chegou no capitulo 4 das missoes: 1 em 30 (1 em 10 de toca)
            boolean ch4 = near instanceof ServerPlayer sp && com.bino.binoschristmas.missions.Missions.unlocked(sp, 4);
            int chance = (ch4 ? RUDOLPH_CHANCE_CH4 : RUDOLPH_CHANCE) / (com.bino.binoschristmas.hat.SantaHatItem.wearing(near) ? 3 : 1);
            if (type != MobSpawnType.BREEDING && random.nextInt(chance) == 0) setRudolph(true);
        }
        h.count++;
        hunger = 40 + random.nextInt(60);
        adultTicks = random.nextInt(100000);
        return super.finalizeSpawn(level, diff, type, h);
    }

    static boolean coldBiome(Holder<Biome> b) { return b.is(Tags.Biomes.IS_COLD_OVERWORLD) || b.is(Tags.Biomes.IS_SNOWY); }

    public static boolean checkSpawn(EntityType<ReindeerEntity> type, LevelAccessor level, MobSpawnType spawn, BlockPos pos, RandomSource r) {
        return level.getBlockState(pos.below()).is(SPAWNABLE_ON) && level.getRawBrightness(pos, 0) > 8;
    }

    @Override public boolean removeWhenFarAway(double d) { return false; }

    // quem passa a ver esta rena recebe a propria confianca nela
    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        sendTrust(p);
    }

    // ------------------------------------------------------------------ corpo

    @Override protected float getWaterSlowDown() { return 0.9f; }   // nadam bem
    @Override public float getVoicePitch() { return super.getVoicePitch() * (male() && !isBaby() ? 0.78f : 1f); }   // macho mais grave
    @Override public int getAmbientSoundInterval() { return 260; }
    @Override public int getMaxHeadYRot() { return 60; }

    @Override protected SoundEvent getAmbientSound() { return state() == REST ? null : ChristmasRegistry.REINDEER_AMBIENT.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return ChristmasRegistry.REINDEER_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ChristmasRegistry.REINDEER_DEATH.get(); }

    @Override
    protected void playStepSound(BlockPos pos, BlockState s) {
        BlockState here = level().getBlockState(pos.above());
        if (s.is(BlockTags.SNOW) || here.is(Blocks.SNOW)) playSound(ChristmasRegistry.REINDEER_STEP_SNOW.get(), 0.3f, 0.9f + random.nextFloat() * 0.2f);
        else super.playStepSound(pos, s);
        // rena de verdade estala os tendoes das patas a cada passo
        if (!isBaby()) playSound(ChristmasRegistry.REINDEER_CLICK.get(), 0.22f, 0.9f + random.nextFloat() * 0.25f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Variant", entityData.get(VARIANT));
        tag.putInt("Dna", dna());
        tag.putInt("Hunger", hunger);
        tag.putLong("AdultTicks", adultTicks);
        tag.putBoolean("Follow", follows());
        owner().ifPresent(u -> tag.putUUID("Owner", u));
        if (herdId != null) tag.putUUID("Herd", herdId);
        if (motherId != null) tag.putUUID("Mother", motherId);
        tag.putBoolean("Migrating", migrating);
        if (migrateTarget != null) tag.putLong("MigrateTo", migrateTarget.asLong());
        if (lightPos != null) tag.putLong("LightPos", lightPos.asLong());
        ListTag tl = new ListTag();
        trust.forEach((u, v) -> { CompoundTag t = new CompoundTag(); t.putUUID("Id", u); t.putInt("V", v); tl.add(t); });
        tag.put("Trust", tl);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(VARIANT, tag.getInt("Variant"));
        entityData.set(DNA, tag.contains("Dna") ? tag.getInt("Dna") : randomDna(random));
        hunger = tag.contains("Hunger") ? tag.getInt("Hunger") : 80;
        adultTicks = tag.getLong("AdultTicks");
        entityData.set(FOLLOW, tag.getBoolean("Follow"));
        entityData.set(OWNER, tag.hasUUID("Owner") ? Optional.of(tag.getUUID("Owner")) : Optional.empty());
        herdId = tag.hasUUID("Herd") ? tag.getUUID("Herd") : null;
        motherId = tag.hasUUID("Mother") ? tag.getUUID("Mother") : null;
        migrating = tag.getBoolean("Migrating");
        migrateTarget = tag.contains("MigrateTo") ? BlockPos.of(tag.getLong("MigrateTo")) : null;
        lightPos = tag.contains("LightPos") ? BlockPos.of(tag.getLong("LightPos")) : null;   // luz que ficou de antes: some no 1o tick
        trust.clear();
        ListTag tl = tag.getList("Trust", Tag.TAG_COMPOUND);
        for (int i = 0; i < tl.size(); i++) trust.put(tl.getCompound(i).getUUID("Id"), tl.getCompound(i).getInt("V"));
    }

    // usados pelos goals
    boolean free() { return !hitched() && !isPassenger() && busyTicks <= 0 && panicTicks <= 0 && alertTicks <= 0 && discoveryTicks <= 0; }
    boolean lyingAllowed() { return coldHere() || level().getBlockState(blockPosition()).is(Blocks.SNOW) || getBlockStateOn().is(BlockTags.SNOW); }
    void runTo(double x, double y, double z, double speed) { getNavigation().moveTo(x, y, z, speed); }
    static boolean isFluidFree(BlockState s) { return s.getFluidState().is(Fluids.EMPTY); }
}
