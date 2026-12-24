package com.bino.binoschristmas.sleigh;

import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.mixin.ServerGamePacketListenerAccessor;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

// Treno de Natal.
//   4 lugares (2 na frente, 2 atras); quem senta primeiro na frente-esquerda dirige (W/S/A/D)
//   bau de 9 espacos atras: agachado + clique direito
//   renas: leve renas domesticadas suas na guia (laco) e clique direito no treno -> elas sao atreladas (ate 5)
//   tesoura no treno: solta as renas
//   velocidade = numero de renas (sem rena o treno nao anda). Com o Rudolph atrelado ele VOA (04/12, estilo elytra):
//   no chao, pulo decola; no ar o treno segue o olhar (vira e sobe/desce com o mouse, sem nunca virar de ponta-cabeca),
//   W acelera, S e Ctrl freiam (Ctrl aos poucos), solto continua embalado; sobe e desce so pelo olhar; parado no ar paira
//   batendo no treno: ele e solido (da para subir nele) e empurra quem estiver no caminho; correndo, da um tranco
// O movimento e feito por quem dirige (como barco e cavalo no jogo), o servidor so confere.
public class SleighEntity extends Entity {
    public static final int MAX_PLAYERS = 4, MAX_REINDEER = 5;
    // (04/12) o treno era pequeno para o jogador: o modelo e desenhado 1,6x maior e tudo abaixo ja esta nessa escala
    public static final float SCALE = 1.6f;
    // (04/12) mais largo para os lados (os jogadores ficavam colados): o modelo e esticado 1,3x so na largura
    public static final float WIDE = 1.3f;
    static final double HALF_W = 9.5 / 16 * SCALE * WIDE, BACK = 19.5 / 16 * SCALE;
    public static final double FRONT = 21.5 / 16 * SCALE;   // casco (blocos)
    // guia das redeas: em cima da borda do painel, bem na frente de quem dirige (banco 0), uma para cada mao
    public static final Vec3 REIN_GUIDE = new Vec3(-0.55, 13.4 / 16 * SCALE, 11 / 16.0 * SCALE);
    public static final double REIN_HALF = 0.23;
    static final float MAX_PITCH = 40f, MAX_BANK = 32f;
    static final double[] SPEED = {0, 0.16, 0.22, 0.27, 0.31, 0.35};   // blocos por tick por numero de renas
    // lugares (x = lado, y = altura do assento, z = para a frente). Bancos do modelo novo: frente z -8..-2 px, tras z 2..9 px
    // (09/12) 0 = frente direita (quem DIRIGE), 1 = frente esquerda, 2 = tras direita, 3 = tras esquerda.
    // No espaco do treno +X e a ESQUERDA de quem olha para a frente. O jogador senta no banco livre mais perto do clique.
    static final Vec3[] SEATS = {new Vec3(-0.55, 1.0, 0.5), new Vec3(0.55, 1.0, 0.5), new Vec3(-0.55, 1.0, -0.55), new Vec3(0.55, 1.0, -0.55)};
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<Integer>[] SEAT_IDS = new EntityDataAccessor[4];   // id da entidade sentada + 1 (0 = vazio)
    static { for (int i = 0; i < 4; i++) SEAT_IDS[i] = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.INT); }
    private Vec3 lastClick;          // onde o jogador clicou (espaco do treno), para escolher o banco
    private java.util.UUID lastClicker;
    // renas: fileiras de 2 na frente do treno (a 1a fileira a 2,6 blocos, cada fileira 1,6 bloco mais longe)
    // (24/12) 3,7 -> 4,3: as patas de tras da fileira mais perto entravam na barra de ferro da ponta da vara (z 2,98)
    static final double HITCH_Z = 4.3, ROW = 1.6;
    public static final Vec3 POLE_TIP = new Vec3(0, 0.53, 2.98);

    private static final EntityDataAccessor<Integer> VIEWERS = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.INT);   // quantos estao com o bau aberto
    private static final EntityDataAccessor<Integer> HURT = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.BOOLEAN);

    // cliente: le o teclado de quem dirige (ligado pelo ClientSetup; no servidor nao faz nada)
    public static java.util.function.Consumer<SleighEntity> clientInput = s -> {};

    private final SimpleContainer chest = new SimpleContainer(9) {
        // tampa do bau: aberta enquanto alguem estiver com o bau aberto
        @Override public void startOpen(Player p) { if (!p.isSpectator()) entityData.set(VIEWERS, entityData.get(VIEWERS) + 1); }
        @Override public void stopOpen(Player p) { if (!p.isSpectator()) entityData.set(VIEWERS, Math.max(0, entityData.get(VIEWERS) - 1)); }
    };

    // ------------------------------------------------------------------ portinhas e tampa do bau (cliente)
    // portas: abrem quando alguem entra ou sai e fecham sozinhas; tampa: aberta enquanto o bau estiver aberto.
    // Os angulos seguem as animacoes do Bino no Blockbench (graus do Blockbench, a porta direita; a esquerda e o espelho).
    static final float[] DOOR_OPEN_T = {0, 0.4f, 0.5f},  DOOR_OPEN_A = {0, 134.5f, 125f};
    static final float[] DOOR_CLOSE_T = {0, 0.3f, 0.4f}, DOOR_CLOSE_A = {125f, -2.68f, 0};
    static final float[] LID_OPEN_T = {0, 0.35f, 0.4f, 0.45f, 0.5f}, LID_OPEN_A = {0, -63.85f, -68.85f, -63.85f, -53.06f};
    static final float[] LID_CLOSE_T = {0, 0.3f, 0.35f},  LID_CLOSE_A = {-53.06f, 4f, 0};
    // (09/12) cada porta abre sozinha, so para quem entra ou sai dos bancos de TRAS (o banco de tras do lado +x e a
    // porta direita, door_r; o do lado -x e a esquerda). Nos bancos da frente ninguem passa pela porta.
    private final boolean[] doorOpen = new boolean[2];
    private final int[] doorTicks = {100, 100}, doorTimer = new int[2];
    private boolean lidOpen;
    private int lidTicks = 100;
    private final int[] lastSeats = {-1, -1, -1, -1};
    /** angulo da porta (0 = direita, 1 = esquerda; graus do Blockbench da porta direita, a esquerda e espelhada no desenho) */
    public float door(int side, float pt) {
        float t = (doorTicks[side] + pt) / 20f;
        return doorOpen[side] ? sample(DOOR_OPEN_T, DOOR_OPEN_A, t) : sample(DOOR_CLOSE_T, DOOR_CLOSE_A, t);
    }
    /** angulo da tampa (graus do Blockbench) */
    public float lid(float pt) { float t = (lidTicks + pt) / 20f; return lidOpen ? sample(LID_OPEN_T, LID_OPEN_A, t) : sample(LID_CLOSE_T, LID_CLOSE_A, t); }
    private static float sample(float[] ts, float[] as, float t) {
        if (t <= ts[0]) return as[0];
        for (int i = 1; i < ts.length; i++) if (t <= ts[i]) {
            float k = (t - ts[i - 1]) / (ts[i] - ts[i - 1]);
            return Mth.lerp(k * k * (3 - 2 * k), as[i - 1], as[i]);
        }
        return as[as.length - 1];
    }
    private void animateParts() {
        // quem entrou ou saiu de um banco de tras abre a porta daquele lado
        for (int i = 2; i < 4; i++) {
            int now = entityData.get(SEAT_IDS[i]);
            if (lastSeats[i] != -1 && now != lastSeats[i]) openDoor(i);
            lastSeats[i] = now;
        }
        for (int side = 0; side < 2; side++) {
            if (doorTimer[side] > 0 && --doorTimer[side] == 0 && doorOpen[side]) {
                doorOpen[side] = false; doorTicks[side] = 0;
                level().playLocalSound(getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.WOODEN_DOOR_CLOSE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.6f, 1.1f, false);
            }
            if (doorTicks[side] < 100) doorTicks[side]++;
        }
        boolean open = entityData.get(VIEWERS) > 0;
        if (open != lidOpen) {
            lidOpen = open; lidTicks = 0;
            level().playLocalSound(getX(), getY(), getZ(), open ? net.minecraft.sounds.SoundEvents.CHEST_OPEN : net.minecraft.sounds.SoundEvents.CHEST_CLOSE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.5f, 1.05f, false);
        }
        if (lidTicks < 100) lidTicks++;
        long now = level().getGameTime();
        watchSeats();
        boarding.entrySet().removeIf(en -> now - en.getValue().at > en.getValue().ticks() || level().getEntity(en.getKey()) instanceof Entity r && r.getVehicle() != this);
    }

    private void openDoor(int seat) {
        int side = seat == 3 ? 0 : 1;                  // banco 3 (+X) fica do lado da peca door_r do modelo; banco 2 (-X) da door_l
        if (!doorOpen[side]) {
            doorOpen[side] = true; doorTicks[side] = 0;
            level().playLocalSound(getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.WOODEN_DOOR_OPEN, net.minecraft.sounds.SoundSource.NEUTRAL, 0.6f, 1.1f, false);
        }
        doorTimer[side] = 36;   // aberta ate quem sobe passar (boardPath)
    }
    public float inForward, inTurn, inPitch, inYaw;
    public boolean inJump, inDown;
    private double speed;
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYRot, lerpXRot;
    private Vec3 lastPos;
    private float steer, steerO;   // (24/12) quanto esta virando (-1..1, positivo = direita), para as maos nas redeas
    public float steer(float pt) { return Mth.lerp(pt, steerO, steer); }
    public float bank, bankO;   // inclinacao de lado nas curvas (voando). A de frente e o xRot (sincronizado pelo jogo)

    public SleighEntity(EntityType<? extends SleighEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(HURT, 0);
        b.define(VIEWERS, 0);
        for (EntityDataAccessor<Integer> a : SEAT_IDS) b.define(a, 0);
        b.define(DAMAGE, 0f);
        b.define(FLYING, false);
    }

    public int hurtTime() { return entityData.get(HURT); }

    // voando (com o Rudolph e fora do chao). Quem dirige sabe na hora; os outros recebem do servidor
    // (18/12) quem dirige usa o que ve na hora: misturar com o valor do servidor (atrasado) fazia o treno "voar" no chao ao pousar
    public boolean flying() { return isControlledByLocalInstance() ? canFly() && !onGround() && !floating : entityData.get(FLYING); }

    // ------------------------------------------------------------------ boiar (08/12): na agua o treno flutua como um barco
    private boolean floating;
    public boolean floating() { return floating; }
    /** altura da superficie da agua que encosta no treno, ou NaN se nao tem agua */
    private double waterSurface() {
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        double top = Double.NaN;
        int x = Mth.floor(getX()), z = Mth.floor(getZ());
        for (int y = Mth.floor(getY() - 0.3); y <= Mth.floor(getY() + 1.2); y++) {
            p.set(x, y, z);
            net.minecraft.world.level.material.FluidState f = level().getFluidState(p);
            if (f.is(net.minecraft.tags.FluidTags.WATER)) top = y + f.getHeight(level(), p);
        }
        return top;
    }

    // estalo das redeas (cliente): quando o treno arranca ou acelera, quem dirige sacode as redeas
    public long flickAt = -100;
    private double lastSpeedSeen;
    public float flick(float pt) {
        float t = (float) (level().getGameTime() - flickAt) + pt;
        return t < 0 || t > 10 ? 0 : Mth.sin(t / 10f * Mth.PI);
    }
    // (18/12) puxando as redeas para frear (0..1, cliente)
    private float pull, pullO;
    public float pull(float pt) { return Mth.lerp(pt, pullO, pull); }
    private void snapReins() {
        flickAt = level().getGameTime();
        level().playLocalSound(getX(), getY(), getZ(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 0.7f, 1.6f, false);
    }

    /** segundos desde o ultimo estalo das redeas */
    public float flickSec(float pt) { return (level().getGameTime() - flickAt + pt) / 20f; }

    // ------------------------------------------------------------------ tremor e animacoes (18/12, so no cliente, so visual)
    // Tremor do chao (mais na terra, menos na neve/gelo): mola amortecida em codigo, porque depende da velocidade e do bloco.
    // Degrau, pouso, decolagem e o balanco voando: animacoes do Blockbench (sleigh.bbmodel, osso "body"), tocadas pelo
    // client/sleigh/SleighAnim, que escreve o resultado em anim[]. Vale para o modelo, as redeas e quem esta sentado
    // (renas nao: elas andam sozinhas).
    private final float[] sh = new float[3], shO = new float[3], shV = new float[3];   // 0 = altura (blocos), 1 = nariz, 2 = lado (graus)
    public final float[] anim = new float[3], animO = new float[3];
    /** animacoes de uma vez tocando: nome -> tick do jogo em que comecou */
    public final java.util.Map<String, Long> played = new java.util.HashMap<>();
    public static java.util.function.Consumer<SleighEntity> clientAnim = s -> {};
    private float flyK;
    public float flyK() { return flyK; }
    private boolean wasGround = true, wasFlying;
    private double lastDy;
    private int bumpCd;
    private void play(String name) { played.put(name, level().getGameTime()); }
    private void sfx(net.minecraft.sounds.SoundEvent e, float vol) {
        level().playLocalSound(getX(), getY(), getZ(), e, SoundSource.NEUTRAL, vol, 0.92f + random.nextFloat() * 0.16f, false);
    }
    private float shake(int i, float pt) { return Mth.lerp(pt, shO[i], sh[i]) + Mth.lerp(pt, animO[i], anim[i]); }
    public float shakeY(float pt) { return shake(0, pt); }
    public float shakePitch(float pt) { return shake(1, pt); }
    public float shakeRoll(float pt) { return shake(2, pt); }
    private void kick(float y, float pitch, float roll) { shV[0] += y; shV[1] += pitch; shV[2] += roll; }
    private float rnd() { return random.nextFloat() - 0.5f; }

    private void shakeTick(double v) {
        System.arraycopy(sh, 0, shO, 0, 3);
        boolean fly = flying(), ground = onGround() && !floating;
        flyK += ((fly ? 1 : 0) - flyK) * 0.08f;
        double dy = getY() - yo;
        if (bumpCd > 0) bumpCd--;
        if (ground) {
            if (v > 0.03) {   // patins batendo no chao
                float r = (float) v * (surface() > 1 ? 0.5f : 1.3f);
                kick(r * 0.05f * rnd(), r * 4f * rnd(), r * 3f * rnd());
            }
            if (wasGround && dy > 0.08 && bumpCd == 0) { play("bump"); sfx(ChristmasRegistry.SLEIGH_BUMP.get(), 0.9f); bumpCd = 10; }   // subiu um bloco
            if (!wasGround && (wasFlying || lastDy < -0.25)) { play("land"); sfx(ChristmasRegistry.SLEIGH_LAND.get(), 1.1f); }        // pousou ou caiu
        }
        if (fly && !wasFlying) {   // decolou: o treno empina e as redeas estalam
            play("takeoff");
            sfx(ChristmasRegistry.SLEIGH_TAKEOFF.get(), 1f);
            if (getControllingPassenger() != null) snapReins();
        }
        wasGround = ground; wasFlying = fly; lastDy = dy;
        for (int i = 0; i < 3; i++) { shV[i] += -sh[i] * 0.3f - shV[i] * 0.3f; sh[i] += shV[i]; }
        boardKicks();
        System.arraycopy(anim, 0, animO, 0, 3);
        clientAnim.accept(this);
    }

    // ------------------------------------------------------------------ subindo no treno (18/12, refeita 24/12; cliente)
    // Quem senta anda ate o lado do banco (dois passos), pisa no patim com as maos na borda, passa para dentro (na frente,
    // pelo vao entre o banco e o painel; atras, pela porta), vira para a frente, cai sentado e assenta. O treno balanca
    // junto. A pose e a animacao "board" do player_sleigh.bbmodel (SleighRider); aqui fica por onde o pe passa, nos mesmos
    // tempos. Trocando de banco (tecla, swapSeat), da um pulinho de um banco para o outro.
    // Visual: o servidor ja poe no banco na hora.
    public static final int BOARD_TICKS = 44, SWAP_TICKS = 14;
    /** segundos da subida em que o pe chega em cada ponto: lado do treno, subindo, patim, piso, em pe la dentro, sentado, fim */
    static final double[] PATH_T = {0, 0.55, 0.8, 1.1, 1.4, 1.6, 1.88, 2.2};
    private record Board(long at, Vec3 from, boolean swap, int side, float yaw) {
        int ticks() { return swap ? SWAP_TICKS : BOARD_TICKS; }
    }
    private final java.util.Map<Integer, Board> boarding = new java.util.HashMap<>();
    private final java.util.Map<Integer, Integer> seatById = new java.util.HashMap<>();
    /** 0..1 da subida ou da troca de banco (1 = sentado) */
    public float boarding(Entity e, float pt) {
        Board b = boarding.get(e.getId());
        return b == null ? 1 : Mth.clamp((level().getGameTime() - b.at + pt) / b.ticks(), 0, 1);
    }
    /** esta pulando de um banco para outro (e nao subindo no treno) */
    public boolean swapping(Entity e) { Board b = boarding.get(e.getId()); return b != null && b.swap; }
    /** subindo: o lado do treno por onde entrou; trocando de banco: o lado para onde vai (+1 = +X, a esquerda do treno) */
    public int boardSide(Entity e) { Board b = boarding.get(e.getId()); return b == null ? 1 : b.side; }
    /** para onde o corpo olhava quando comecou a subir (graus, a partir da frente do treno) */
    public float boardYaw(Entity e) { Board b = boarding.get(e.getId()); return b == null ? 0 : b.yaw; }

    // caminho no espaco do treno, no ponto de montaria (pe + 0,6; sentado = seat)
    private Vec3 boardPath(Board b, Vec3 seat, float t) {
        if (b.swap) { float k = smooth(t); return b.from.lerp(seat, k).add(0, Mth.sin(k * Mth.PI) * 0.4, 0); }
        double z = seat.z < 0 ? -0.05 : 0.85, g = b.from.y;                       // no vao da porta / na frente do banco
        double in = seat.x * b.side > 0 ? 0.58 * b.side : seat.x;                 // entrou pelo outro lado: atravessa por dentro
        return path(PATH_T, new Vec3[]{b.from, new Vec3(1.65 * b.side, g, z), new Vec3(1.5 * b.side, g + 0.05, z),
                new Vec3(1.12 * b.side, 0.78, z), new Vec3(0.8 * b.side, 1.24, z), new Vec3(in, 1.3, z), seat.add(0, -0.05, 0), seat}, t * 2.2);
    }
    // curva de Hermite por todos os pontos: passa por eles sem parar em cada um
    private static Vec3 path(double[] ts, Vec3[] p, double t) {
        int i = 0;
        while (i < ts.length - 2 && t > ts[i + 1]) i++;
        double h = ts[i + 1] - ts[i], k = Mth.clamp((t - ts[i]) / h, 0, 1), k2 = k * k, k3 = k2 * k;
        return p[i].scale(2 * k3 - 3 * k2 + 1).add(slope(ts, p, i).scale(h * (k3 - 2 * k2 + k)))
                .add(p[i + 1].scale(3 * k2 - 2 * k3)).add(slope(ts, p, i + 1).scale(h * (k3 - k2)));
    }
    private static Vec3 slope(double[] ts, Vec3[] p, int i) {
        return i == 0 || i == ts.length - 1 ? Vec3.ZERO : p[i + 1].subtract(p[i - 1]).scale(1 / (ts[i + 1] - ts[i - 1]));
    }
    // o treno sente o peso: pe no patim (pende para aquele lado), pe la dentro e o corpo caindo no banco
    private void boardKicks() {
        long now = level().getGameTime();
        for (Board b : boarding.values()) {
            if (b.swap) continue;
            long t = now - b.at;
            if (t == 17) { kick(-0.03f, 0f, -b.side * 2.5f); sfx(SoundEvents.WOOD_STEP, 0.7f); }
            if (t == 28) { kick(-0.02f, 0.4f, -b.side * 0.8f); sfx(SoundEvents.WOOD_STEP, 0.9f); }
            if (t == 38) { kick(-0.05f, 1.2f, 0f); sfx(SoundEvents.WOOL_PLACE, 0.8f); }
        }
    }

    // ------------------------------------------------------------------ redeas na mao (24/12, cliente)
    /** segundos da animacao reins_grab em que a mao fecha na redea */
    public static final float GRIP = 0.42f;
    private long gripAt = -1;
    private void gripTick() {
        LivingEntity d = getControllingPassenger();
        if (d == null || reindeer().isEmpty() || boarding(d, 0) < 1) { gripAt = -1; return; }
        if (gripAt < 0) gripAt = level().getGameTime();
        if (level().getGameTime() - gripAt == 9) sfx(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6f);
    }
    /** segundos desde que quem dirige foi pegar as redeas; -1 = ninguem com elas (subindo, sem renas) */
    public float gripSec(float pt) { return gripAt < 0 ? -1 : (level().getGameTime() - gripAt + pt) / 20f; }
    public boolean gripping(Player p) { return gripAt >= 0 && getControllingPassenger() == p; }

    // cliente: alguem mudou de banco (troca pela tecla) -> pulinho do banco antigo para o novo
    private void watchSeats() {
        java.util.Map<Integer, Integer> now = new java.util.HashMap<>();
        for (int i = 0; i < 4; i++) {
            int id = entityData.get(SEAT_IDS[i]) - 1;
            if (id < 0) continue;
            now.put(id, i);
            Integer old = seatById.get(id);
            Entity e = level().getEntity(id);
            if (old != null && old != i && e != null && !boarding.containsKey(id))
                boarding.put(id, new Board(level().getGameTime(), SEATS[old].add(0, e instanceof SnowGolem ? -0.45 : 0, 0), true, SEATS[i].x >= SEATS[old].x ? 1 : -1, 0));
        }
        seatById.clear();
        seatById.putAll(now);
    }

    // ------------------------------------------------------------------ trocar de banco (24/12, servidor)
    // Tecla "Trocar de lugar" (SleighClient): vai para o proximo banco, na volta frente-direita -> frente-esquerda ->
    // tras-esquerda -> tras-direita. Banco vago: so muda. Golem de neve: os dois trocam (golem nunca vai para o banco de
    // quem dirige). Outro jogador: pula esse banco.
    static final int[] RING = {0, 1, 3, 2};
    public void swapSeat(Player p) {
        int cur = seatOf(p);
        if (cur < 0 || p.getVehicle() != this) return;
        int at = 0;
        while (RING[at] != cur) at++;
        for (int k = 1; k < 4; k++) {
            int j = RING[(at + k) % 4];
            Entity o = inSeat(j);
            if (o instanceof Player || (o instanceof SnowGolem && cur == 0)) continue;
            entityData.set(SEAT_IDS[j], p.getId() + 1);
            entityData.set(SEAT_IDS[cur], o == null ? 0 : o.getId() + 1);
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.WOOD_STEP, SoundSource.NEUTRAL, 0.8f, 1.1f);
            return;
        }
    }
    public static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }

    // ------------------------------------------------------------------ passageiros

    public List<ReindeerEntity> reindeer() {
        List<ReindeerEntity> l = new ArrayList<>();
        for (Entity e : getPassengers()) if (e instanceof ReindeerEntity r) l.add(r);
        l.sort((a, b) -> Boolean.compare(b.isRudolph(), a.isRudolph()));   // Rudolph vai na frente
        return l;
    }

    List<Player> players() {
        List<Player> l = new ArrayList<>();
        for (Entity e : getPassengers()) if (e instanceof Player p) l.add(p);
        return l;
    }

    public boolean canFly() {
        for (Entity e : getPassengers()) if (e instanceof ReindeerEntity r && r.isRudolph()) return true;
        return false;
    }

    // bancos ocupados (jogadores + golens de neve). Os 4 bancos sao os mesmos de sempre: golem ocupa lugar de gente.
    private int seated() {
        int n = 0;
        for (Entity e : getPassengers()) if (e instanceof Player || e instanceof SnowGolem) n++;
        return n;
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (e instanceof Player) return seated() < MAX_PLAYERS;
        // golem: nunca no banco do motorista (o 0), entao no maximo 3
        if (e instanceof SnowGolem) return seated() < MAX_PLAYERS && (inSeat(1) == null || inSeat(2) == null || inSeat(3) == null);
        if (e instanceof ReindeerEntity) return reindeer().size() < MAX_REINDEER;
        return false;
    }

    /** banco do jogador (0..3) ou -1 */
    public int seatOf(Entity e) {
        for (int i = 0; i < 4; i++) if (entityData.get(SEAT_IDS[i]) == e.getId() + 1) return i;
        return -1;
    }
    @Nullable
    private Entity inSeat(int i) {
        int id = entityData.get(SEAT_IDS[i]) - 1;
        if (id < 0) return null;
        Entity e = level().getEntity(id);
        return e != null && e.getVehicle() == this ? e : null;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (level().isClientSide && e instanceof Player p) {   // de onde ele vem (antes do jogo colocar no banco)
            // (24/12) o servidor manda a lista de passageiros inteira de novo quando muda qualquer um (golem subindo, rena
            // atrelada): quem ja estava sentado ou subindo nao recomeca. Antes isso cancelava a subida nos bancos da frente
            Vec3 from = e.position().subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD).add(0, 0.6, 0);
            if (tickCount > 5 && from.length() < 6 && !boarding.containsKey(e.getId()) && !seatById.containsKey(e.getId())) {
                boarding.put(e.getId(), new Board(level().getGameTime(), from, false, from.x >= 0 ? 1 : -1, Mth.wrapDegrees(p.yBodyRot - getYRot())));
                p.yBodyRot = p.yBodyRotO = getYRot();
            }
        }
        if (!level().isClientSide && e instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.SLEIGH);   // missao
        if (level().isClientSide || seatOf(e) >= 0) return;
        if (e instanceof SnowGolem) {   // golem: bancos de tras primeiro, nunca o do motorista
            for (int i : new int[]{3, 2, 1}) if (inSeat(i) == null) { entityData.set(SEAT_IDS[i], e.getId() + 1); return; }
            return;
        }
        if (!(e instanceof Player)) return;
        // banco livre mais perto de onde o jogador clicou (sem clique: mais perto dele)
        Vec3 at = lastClick != null && e.getUUID().equals(lastClicker) ? lastClick
                : e.position().subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD);
        int best = -1; double bd = Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            if (inSeat(i) != null) continue;
            double dd = Math.pow(SEATS[i].x - at.x, 2) + Math.pow(SEATS[i].z - at.z, 2);
            if (dd < bd) { bd = dd; best = i; }
        }
        if (best >= 0) entityData.set(SEAT_IDS[best], e.getId() + 1);
        lastClick = null;
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        climbs.remove(e.getId());
        if (!level().isClientSide) { int i = seatOf(e); if (i >= 0) entityData.set(SEAT_IDS[i], 0); }
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return inSeat(0) instanceof Player p ? p : null;   // quem esta na frente direita dirige
    }

    public Vec3 localOffset(Entity e) {
        if (e instanceof ReindeerEntity r) {
            List<ReindeerEntity> list = reindeer();
            int n = list.size(), i = Math.max(0, list.indexOf(r));
            // com numero impar, a primeira (o Rudolph, se tiver) vai sozinha la na frente; o resto em pares
            if (n % 2 == 1) {
                if (i == 0) return new Vec3(0, 0, HITCH_Z + ROW * (n / 2));
                i--;
            }
            int rows = n / 2, row = rows - 1 - i / 2;   // as primeiras da lista ficam mais na frente
            return new Vec3(i % 2 == 0 ? 0.55 : -0.55, 0, HITCH_Z + ROW * row);
        }
        int i = seatOf(e);
        Vec3 seat = SEATS[i >= 0 ? i : 3];
        return e instanceof SnowGolem ? seat.add(0, -0.45, 0) : seat;   // o golem afunda no banco (a bola de baixo fica dentro do treno)
    }

    // gira um ponto do espaco do treno (x = esquerda, y = cima, z = frente) para o mundo: inclinacao de lado, de frente e o rumo
    public Vec3 rot(Vec3 v, float yaw, float pitch, float bank) {
        return v.zRot(-bank * Mth.DEG_TO_RAD).xRot(-pitch * Mth.DEG_TO_RAD).yRot(-yaw * Mth.DEG_TO_RAD);
    }
    public Vec3 rot(Vec3 v, float pt) {
        return rot(v, Mth.rotLerp(pt, yRotO, getYRot()), Mth.lerp(pt, xRotO, getXRot()), Mth.lerp(pt, bankO, bank));
    }
    public float pitch(float pt) { return Mth.lerp(pt, xRotO, getXRot()); }
    public float bank(float pt) { return Mth.lerp(pt, bankO, bank); }
    /** ponto do treno no mundo, com o tremor (para o que fica preso no modelo: vara, guia das redeas) */
    public Vec3 at(Vec3 local, float pt) {
        return getPosition(pt).add(0, shakeY(pt), 0).add(rot(local, Mth.rotLerp(pt, yRotO, getYRot()), pitch(pt) + shakePitch(pt), bank(pt) + shakeRoll(pt)));
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity e) {
        if (level().isClientSide && !(e instanceof ReindeerEntity)) {   // sentados acompanham o tremor; quem esta subindo, o caminho
            Vec3 local = localOffset(e);
            Board b = boarding.get(e.getId());
            float t = boarding(e, 0);
            if (b != null && t < 1) local = seatOf(e) < 0 ? b.from : boardPath(b, local, t);   // o banco chega do servidor logo depois
            return position().add(0, sh[0] + anim[0], 0).add(rot(local, getYRot(), getXRot() + sh[1] + anim[1], bank + sh[2] + anim[2]));
        }
        return position().add(rot(localOffset(e), getYRot(), getXRot(), bank));
    }

    // ------------------------------------------------------------------ renas subindo blocos (18/12)
    // Antes as renas (passageiras, sem colisao) atravessavam paredes. Agora sobem degraus de ate 1,25 bloco no lugar delas,
    // e uma parede mais alta na frente de uma rena para o treno.
    static final double REINDEER_STEP = 1.25;
    private final java.util.Map<Integer, Double> climbs = new java.util.HashMap<>();
    /** quanto a rena precisa subir para caber em p (pes), ou NaN se nem subindo cabe */
    private double climb(ReindeerEntity r, Vec3 p) {
        net.minecraft.world.phys.AABB box = r.getDimensions(r.getPose()).makeBoundingBox(p).deflate(0.1, 0, 0.1);
        double max = onGround() ? REINDEER_STEP : 3;   // no ar, descendo de nariz baixo, as renas ficam mais abaixo do treno
        for (double dy = 0; dy <= max + 1e-6; dy += 0.25) if (level().noCollision(r, box.move(0, dy, 0))) return dy;
        return Double.NaN;
    }
    private Vec3 reindeerFeet(ReindeerEntity r, Vec3 at) {
        return at.add(rot(localOffset(r), getYRot(), getXRot(), bank)).subtract(r.getVehicleAttachmentPoint(this));
    }
    /** alguma rena bate numa parede alta se o treno andar delta (e antes nao batia) */
    private boolean reindeerBlocked(Vec3 delta) {
        for (ReindeerEntity r : reindeer())
            if (Double.isNaN(climb(r, reindeerFeet(r, position().add(delta)))) && !Double.isNaN(climb(r, reindeerFeet(r, position())))) return true;
        return false;
    }

    @Override
    protected void positionRider(Entity e, MoveFunction move) {
        if (e instanceof ReindeerEntity r) {   // sobe o degrau aos poucos (e desce aos poucos)
            Vec3 p = reindeerFeet(r, position());
            double want = climb(r, p);
            double cur = climbs.getOrDefault(r.getId(), 0.0);
            cur += Mth.clamp((Double.isNaN(want) ? cur : want) - cur, -0.2, 0.35);
            climbs.put(r.getId(), cur);
            move.accept(r, p.x, p.y + cur, p.z);
        } else super.positionRider(e, move);
        if (e instanceof ReindeerEntity r) {   // as renas olham para a frente do treno
            r.setYRot(getYRot());
            r.setYBodyRot(getYRot());
            r.setYHeadRot(getYRot());
            r.fallDistance = 0;
        } else {
            e.fallDistance = 0;
            if (e instanceof Player p && level().isClientSide) {   // (24/12) corpo de frente para o treno; quem vai de carona vira o corpo se olhar para tras
                float d = Mth.wrapDegrees(p.getYHeadRot() - getYRot());
                p.yBodyRot = getYRot() + (inSeat(0) == p || boarding(p, 0) < 1 ? 0 : d - Mth.clamp(d, -75, 75));
            }
            if (e instanceof SnowGolem g) g.setYBodyRot(getYRot());   // golem sentado olhando para a frente (a cabeca ainda vira)
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        Vec3 side = new Vec3(HALF_W + 0.8, 0, 0).yRot(-getYRot() * Mth.DEG_TO_RAD);
        Vec3 p = position().add(side);
        return level().noCollision(e, e.getBoundingBox().move(p.subtract(e.position()))) ? p : super.getDismountLocationForPassenger(e);
    }

    // ------------------------------------------------------------------ clique

    // o jogo chama isto antes do interact, com o ponto do clique (relativo ao treno): guarda para escolher o banco
    @Override
    public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
        lastClick = hit.yRot(getYRot() * Mth.DEG_TO_RAD);   // mundo -> espaco do treno
        lastClicker = player.getUUID();
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean client = level().isClientSide;
        // bau: clique na traseira do treno (onde o bau fica; agachado tambem abre de qualquer lugar)
        boolean back = lastClick != null && player.getUUID().equals(lastClicker) && lastClick.z < -0.95;
        if ((back || player.isSecondaryUseActive()) && !stack.is(Items.SHEARS)) {   // bau
            lastClick = null;
            if (!client) player.openMenu(new SimpleMenuProvider((id, inv, p) -> new ChestMenu(MenuType.GENERIC_9x1, id, inv, chest, 1),
                    Component.translatable("container.binoschristmas.sleigh")));
            return InteractionResult.sidedSuccess(client);
        }
        if (stack.is(Items.SHEARS)) {   // soltar as renas
            if (!client) for (ReindeerEntity r : reindeer()) { r.stopRiding(); r.setPos(position().add(localOffset(r).yRot(-getYRot() * Mth.DEG_TO_RAD))); }
            return InteractionResult.sidedSuccess(client);
        }
        // atrelar renas que o jogador esta levando na guia
        List<ReindeerEntity> led = level().getEntitiesOfClass(ReindeerEntity.class, getBoundingBox().inflate(12), r -> r.getLeashHolder() == player);
        if (!led.isEmpty()) {
            if (!client) for (ReindeerEntity r : led) {
                if (!r.isOwnedBy(player) || r.isBaby()) { player.displayClientMessage(Component.translatable("message.binoschristmas.sleigh_not_yours"), true); continue; }
                if (reindeer().size() >= MAX_REINDEER) { player.displayClientMessage(Component.translatable("message.binoschristmas.sleigh_full"), true); break; }
                r.dropLeash(true, false);
                if (!player.getAbilities().instabuild) player.getInventory().add(new ItemStack(Items.LEAD));
                r.startRiding(this, true);
                level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1f, 0.9f);   // (24/12) treno sem sinos: som do arreio
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (client) return InteractionResult.SUCCESS;
        return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    // ------------------------------------------------------------------ dano (quebra como barco)

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (isInvulnerableTo(src) || level().isClientSide || isRemoved()) return true;
        if (src.getEntity() != null && hasPassenger(src.getEntity())) return false;   // quem esta dentro nao quebra o treno
        entityData.set(HURT, 10);
        entityData.set(DAMAGE, entityData.get(DAMAGE) + amount * 10);
        markHurt();
        boolean creative = src.getEntity() instanceof Player p && p.getAbilities().instabuild;
        if (creative || entityData.get(DAMAGE) > 60) {
            if (!creative && level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) spawnAtLocation(ChristmasRegistry.SLEIGH_ITEM.get());
            Containers.dropContents(level(), this, chest);
            ejectPassengers();
            discard();
        }
        return true;
    }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return true; }   // solido: nao da para atravessar andando; da para subir nele
    @Override public float maxUpStep() { return 1.0f; }
    @Override public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }
    @Override protected void checkFallDamage(double y, boolean ground, BlockState s, net.minecraft.core.BlockPos p) { fallDistance = 0; }
    @Override public ItemStack getPickResult() { return new ItemStack(ChristmasRegistry.SLEIGH_ITEM.get()); }

    // ------------------------------------------------------------------ movimento

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x; lerpY = y; lerpZ = z; lerpYRot = yRot; lerpXRot = xRot; lerpSteps = 10;
    }

    @Override
    public void tick() {
        if (entityData.get(HURT) > 0) entityData.set(HURT, entityData.get(HURT) - 1);
        if (entityData.get(DAMAGE) > 0) entityData.set(DAMAGE, Math.max(0, entityData.get(DAMAGE) - 1));
        super.tick();
        if (level().isClientSide) animateParts();
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
            if (level().isClientSide) clientInput.accept(this);
            else { inForward = inTurn = 0; inJump = inDown = false; }   // sem motorista
            drive();
            move(MoverType.SELF, getDeltaMovement());
        } else {
            if (lerpSteps > 0) { lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot); lerpSteps--; }
            if (!level().isClientSide) setDeltaMovement(Vec3.ZERO);
        }
        // inclina de lado nas curvas (voando); calculado igual em todo lado pelo quanto o treno virou
        bankO = bank;
        float turned = Mth.wrapDegrees(getYRot() - yRotO);
        steerO = steer;
        steer += (Mth.clamp(turned / 3f, -1, 1) - steer) * 0.25f;
        float bankTarget = flying() ? Mth.clamp(turned * 7f, -MAX_BANK, MAX_BANK) : 0f;
        bank += (bankTarget - bank) * 0.12f;
        if (!level().isClientSide) ram();
        // (08/12) passando por cima de uma chamine ligada: ela puxa o primeiro presente do bau
        if (!level().isClientSide && tickCount % 2 == 0 && com.bino.binoschristmas.chimney.Chimney.sleighPass(level(), blockPosition(), chest)
                && getControllingPassenger() instanceof ServerPlayer sp)
            com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Secrets.SKY_GIFT);   // missao secreta

        if (!isControlledByLocalInstance()) { double sf = waterSurface(); floating = !Double.isNaN(sf) && sf > getY() - 0.1; }
        if (!level().isClientSide) entityData.set(FLYING, canFly() && !onGround() && !floating);
        if (!level().isClientSide && canFly() && !onGround() && !floating) {   // o servidor nao expulsa ninguem por "voar"
            for (Player p : players()) if (p instanceof ServerPlayer sp) {
                ((ServerGamePacketListenerAccessor) sp.connection).binoschristmas$setAboveGroundVehicleTickCount(0);
                ((ServerGamePacketListenerAccessor) sp.connection).binoschristmas$setAboveGroundTickCount(0);
            }
        }
        if (level().isClientSide) clientFx();
    }

    private void drive() {
        int n = reindeer().size();
        boolean fly = n > 0 && canFly();
        boolean driver = getControllingPassenger() != null;
        float fwd = n == 0 ? 0 : inForward, turn = n == 0 ? 0 : inTurn;
        double max = SPEED[Math.min(n, 5)];
        double surf = waterSurface();
        floating = !Double.isNaN(surf) && surf > getY() - 0.1;
        if (fly && !onGround() && !floating) { flyTick(fwd, max, driver); return; }
        // ---- no chao (ou sem o Rudolph): A/D vira, W/S acelera; o nariz volta a ficar reto
        setXRot(getXRot() * 0.8f);
        if (turn != 0) setYRot(getYRot() - turn * (3.6f - (float) Math.min(1.5, Math.abs(speed) * 3)));
        max *= floating ? 0.7 : surface();
        double target = fwd > 0 ? max : fwd < 0 ? -max * 0.25 : 0;
        speed += (target - speed) * (fwd != 0 ? 0.05 : onGround() || !fly ? 0.06 : 0.02);
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        double vy = getDeltaMovement().y;
        if (inDown) speed *= 0.95;   // (07/12) Ctrl freia aos poucos
        boolean takeoff = fly && driver && fwd > 0 && speed > max * 0.5 && inPitch < -20;   // decola correndo e olhando para cima
        if (takeoff) vy = 0.42;   // decola (pulo, ou correndo e olhando para cima)
        else if (floating) {
            // boia: o casco fica 0,25 abaixo da superficie, balancando de leve com as ondas
            double want = surf - 0.25 + Mth.sin(tickCount * 0.12f) * 0.03;
            vy = Mth.clamp((want - getY()) * 0.25, -0.15, 0.2);
        } else {
            vy = onGround() ? -0.04 : Math.max(vy - 0.08, -1.5);
            vy *= 0.98;
        }
        setDeltaMovement(dir.scale(speed).add(0, vy, 0));
        if (reindeerBlocked(new Vec3(getDeltaMovement().x, 0, getDeltaMovement().z))) { speed = 0; setDeltaMovement(0, vy, 0); }
    }

    // ---- voando, estilo elytra (com o Rudolph). O treno persegue o olhar de quem dirige, com embalo
    private void flyTick(float fwd, double max, boolean driver) {
        double top = max * 1.3, cap = max * 1.9;
        float pitch = getXRot();
        if (driver) {
            // rumo: segue o olhar (mais devagar quanto mais rapido; sem tranco)
            float diff = Mth.wrapDegrees(inYaw - getYRot());
            float rate = 6.5f - (float) Math.min(2.5, speed * 5);
            setYRot(getYRot() + Mth.clamp(diff * 0.14f, -rate, rate));
            // nariz: segue o olhar com uma folga no meio (olhando quase reto, voa reto) e nunca passa de 40 graus
            float look = Math.abs(inPitch) < 10 ? 0 : inPitch - Math.signum(inPitch) * 10;
            float want = speed < 0.05 ? 0 : Mth.clamp(look, -MAX_PITCH, MAX_PITCH);
            pitch += Mth.clamp((want - pitch) * 0.12f, -3f, 3f);
            // embalo: W acelera, S freia, solto vai perdendo devagar; mergulhar ganha velocidade, subir perde
            if (fwd > 0) speed += (top - speed) * 0.035;
            else if (fwd < 0) speed *= 0.92;
            if (inDown) speed *= 0.95;   // (07/12) Ctrl freia aos poucos
            else speed *= 0.996;
            speed += Mth.sin(pitch * Mth.DEG_TO_RAD) * 0.012;
            speed = Mth.clamp(speed, 0, cap);
        } else {   // sem motorista: perde velocidade e desce planando
            speed *= 0.97;
            pitch *= 0.9f;
        }
        setXRot(pitch);
        float yaw = getYRot() * Mth.DEG_TO_RAD, pr = pitch * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        double vy = -Mth.sin(pr) * speed;   // a altitude fica onde esta se nada for apertado
        if (driver) {
        } else vy = -0.1;
        Vec3 target = dir.scale(Mth.cos(pr) * speed).add(0, vy, 0);
        if (driver && speed < 0.05) target = target.add(0, Mth.sin(tickCount * 0.08f) * 0.012, 0);   // pairando: sobe e desce de leve
        setDeltaMovement(getDeltaMovement().lerp(target, 0.14));   // fluidez: a velocidade de verdade persegue a desejada
        // (18/12) voando NAO para por causa das renas: descendo para pousar, o nariz baixo poe as renas no chao antes do
        // treno, e isso travava o treno no ar (tremendo, sem conseguir pousar). No ar elas so sobem por cima do chao.
    }

    // ---- batida: o treno e solido e empurra quem esta no caminho (no servidor). Rapido, da um tranco e machuca os bichos
    private int ramCooldown;
    private void ram() {
        Vec3 now = position();
        Vec3 vel = lastPos == null ? Vec3.ZERO : now.subtract(lastPos);
        lastPos = now;
        if (ramCooldown > 0) ramCooldown--;
        double v = vel.length();
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        for (Entity e : level().getEntities(this, getBoundingBox().inflate(FRONT, 0.5, FRONT), x -> x.isAlive() && !x.isSpectator() && !hasIndirectPassenger(x) && x.isPushable())) {
            Vec3 rel = e.position().subtract(now).yRot(yaw);   // no espaco do treno (sem a inclinacao)
            double hw = e.getBbWidth() / 2;
            if (Math.abs(rel.x) > HALF_W + hw || rel.z > FRONT + hw || rel.z < -BACK - hw) continue;
            if (e.getY() > getY() + 1.25 || e.getY() + e.getBbHeight() < getY()) continue;   // em cima do treno ou embaixo dele
            double side = rel.x >= 0 ? 1 : -1;
            Vec3 out = new Vec3(side, 0, 0).yRot(-yaw);
            Vec3 push;
            if (v > 0.18 && ramCooldown == 0) {   // tranco
                push = out.scale(0.5).add(vel.normalize().scale(v * 1.6)).add(0, 0.35, 0);
                if (e instanceof LivingEntity le && !(e instanceof Player)) le.hurt(damageSources().generic(), (float) Math.min(6, v * 14));
                level().playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 0.8f, 0.8f);
                ramCooldown = 6;
            } else push = out.scale(0.12).add(vel);   // so tira do caminho
            e.setDeltaMovement(e.getDeltaMovement().add(push));
            e.hurtMarked = true;
        }
    }

    // neve e gelo deslizam melhor
    public double surface() {
        if (!onGround()) return 1;
        BlockState s = getBlockStateOn();
        if (s.is(BlockTags.SNOW) || s.is(BlockTags.ICE) || level().getBlockState(blockPosition()).is(net.minecraft.world.level.block.Blocks.SNOW)) return 1.15;
        return 0.8;
    }

    public double speed() { return speed; }

    // velocidade total (com a vertical), vista por qualquer cliente
    // (18/12) sempre pelo quanto andou: vale para quem dirige, para os outros e em replay (antes, no Flashback, dava 0 e as renas paravam)
    public double speed3d() { return position().subtract(xo, yo, zo).length(); }

    // velocidade vista por qualquer cliente (quem dirige sabe a sua; os outros medem quanto andou)
    public double visualSpeed() { return new Vec3(getX() - xo, 0, getZ() - zo).length(); }

    private void clientFx() {
        double v = isControlledByLocalInstance() ? Math.abs(speed) : new Vec3(getX() - xo, 0, getZ() - zo).length();
        // arrancou (ou acelerou de novo depois de ir devagar): estalo das redeas
        boolean pushing = isControlledByLocalInstance() ? inForward > 0 && v < SPEED[Math.min(5, reindeer().size())] * 0.6 : v - lastSpeedSeen > 0.015;
        boolean driven = getControllingPassenger() != null && !reindeer().isEmpty();
        long since = level().getGameTime() - flickAt;
        if (driven && pushing && since > 30) snapReins();
        // (18/12) embalado, de vez em quando sacode as redeas para manter o ritmo
        else if (driven && v > 0.1 && since > 90 && random.nextFloat() < 0.03f) snapReins();
        // freando (S/Ctrl; quem nao dirige ve o treno perdendo velocidade): puxa as redeas
        boolean braking = isControlledByLocalInstance() ? (inForward < 0 || inDown) && v > 0.03 : v - lastSpeedSeen < -0.008;
        pullO = pull;
        pull += ((driven && braking ? 1 : 0) - pull) * 0.25f;
        lastSpeedSeen = v;
        gripTick();
        shakeTick(v);
        groundFx(v);
        if (canFly() && !onGround() && !floating && v > 0.05 && random.nextFloat() < 0.7f) {   // rastro magico voando
            Vec3 back = position().add(new Vec3((random.nextDouble() - 0.5) * 1.2, 0.1, -1.2).yRot(-getYRot() * Mth.DEG_TO_RAD));
            level().addParticle(new DustParticleOptions(new Vector3f(1f, 0.85f, 0.4f), 1.1f), back.x, back.y, back.z, 0, -0.02, 0);
        }
    }

    // (08/12) patins levantando o bloco do chao (neve, terra, areia...) e espirrando agua quando boia
    private void groundFx(double v) {
        if (v < 0.04) return;
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        int n = Math.min(18, 3 + (int) (v * 40));   // (14/12) mais particulas (antes ate 6)
        if (floating) {
            for (int i = 0; i < n; i++) {
                double side = (random.nextBoolean() ? 1 : -1) * (0.75 + random.nextDouble() * 0.3) * WIDE;
                Vec3 p = position().add(new Vec3(side, 0.3, (random.nextDouble() - 0.6) * 2.4).yRot(-yaw));
                level().addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH, p.x, p.y, p.z, 0, 0.1, 0);
                if (random.nextFloat() < 0.3f) level().addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE, p.x, p.y - 0.3, p.z, 0, 0.05, 0);
            }
            return;
        }
        if (!onGround()) return;
        // o que esta embaixo: a camada de neve se tiver, senao o bloco do chao
        net.minecraft.core.BlockPos at = blockPosition();
        BlockState st = level().getBlockState(at);
        if (st.isAir() || !st.getFluidState().isEmpty()) { at = at.below(); st = level().getBlockState(at); }
        if (st.isAir() || st.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE) return;
        net.minecraft.core.particles.BlockParticleOption opt = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, st);
        for (int i = 0; i < n; i++) {
            double side = (random.nextBoolean() ? 1 : -1) * 7 / 16.0 * SCALE * WIDE;   // em cima de cada patim (x = 7 px no modelo)
            Vec3 p = position().add(new Vec3(side + (random.nextDouble() - 0.5) * 0.2, 0.08, 0.6 - random.nextDouble() * 2.4).yRot(-yaw));
            Vec3 kick = new Vec3((random.nextDouble() - 0.5) * 0.15, 0.08 + random.nextDouble() * v, -v * 0.6).yRot(-yaw);
            level().addParticle(opt, p.x, p.y, p.z, kick.x, kick.y, kick.z);
        }
    }

    // ------------------------------------------------------------------ salvar

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        NonNullList<ItemStack> items = chest.getItems();
        items.replaceAll(s -> ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(tag, items, registryAccess());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        net.minecraft.world.ContainerHelper.saveAllItems(tag, chest.getItems(), registryAccess());
    }

}
