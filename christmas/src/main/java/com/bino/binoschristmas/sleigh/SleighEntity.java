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
//   velocidade = numero de renas (sem rena o treno nao anda). Com o Rudolph atrelado ele VOA: olhe para cima/baixo e
//   segure W; pulo sobe
// O movimento e feito por quem dirige (como barco e cavalo no jogo), o servidor so confere.
public class SleighEntity extends Entity {
    public static final int MAX_PLAYERS = 4, MAX_REINDEER = 5;
    // (04/12) o treno era pequeno para o jogador: o modelo e desenhado 1,6x maior e tudo abaixo ja esta nessa escala
    public static final float SCALE = 1.6f;
    static final double[] SPEED = {0, 0.16, 0.22, 0.27, 0.31, 0.35};   // blocos por tick por numero de renas
    // lugares (x = lado, y = altura do assento, z = para a frente). Bancos do modelo: frente z -8..-2 px, tras z 4..10 px
    static final Vec3[] SEATS = {new Vec3(0.4, 1.0, 0.5), new Vec3(-0.4, 1.0, 0.5), new Vec3(0.4, 1.0, -0.7), new Vec3(-0.4, 1.0, -0.7)};
    // renas: fileiras de 2 na frente do treno (a 1a fileira a 2,6 blocos, cada fileira 1,6 bloco mais longe)
    static final double HITCH_Z = 3.7, ROW = 1.6;
    public static final Vec3 POLE_TIP = new Vec3(0, 0.53, 2.98);

    private static final EntityDataAccessor<Integer> HURT = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(SleighEntity.class, EntityDataSerializers.BOOLEAN);

    // cliente: le o teclado de quem dirige (ligado pelo ClientSetup; no servidor nao faz nada)
    public static java.util.function.Consumer<SleighEntity> clientInput = s -> {};

    private final SimpleContainer chest = new SimpleContainer(9);
    public float inForward, inTurn, inPitch;
    public boolean inJump;
    private double speed;
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYRot;
    private int bellTimer;
    public float tilt, tiltO;   // inclinacao visual (voando)

    public SleighEntity(EntityType<? extends SleighEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(HURT, 0);
        b.define(DAMAGE, 0f);
        b.define(FLYING, false);
    }

    public int hurtTime() { return entityData.get(HURT); }

    // voando (com o Rudolph e fora do chao). Quem dirige sabe na hora; os outros recebem do servidor
    public boolean flying() { return isControlledByLocalInstance() ? canFly() && !onGround() : entityData.get(FLYING); }

    // estalo das redeas (cliente): quando o treno arranca ou acelera, quem dirige sacode as redeas
    public long flickAt = -100;
    private double lastSpeedSeen;
    public float flick(float pt) {
        float t = (float) (level().getGameTime() - flickAt) + pt;
        return t < 0 || t > 10 ? 0 : Mth.sin(t / 10f * Mth.PI);
    }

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

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (e instanceof Player) return players().size() < MAX_PLAYERS;
        if (e instanceof ReindeerEntity) return reindeer().size() < MAX_REINDEER;
        return false;
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        for (Entity e : getPassengers()) if (e instanceof Player p) return p;   // o primeiro a sentar dirige
        return null;
    }

    Vec3 localOffset(Entity e) {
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
        int i = players().indexOf(e);
        return SEATS[Mth.clamp(i, 0, 3)];
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity e) {
        return position().add(localOffset(e).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    @Override
    protected void positionRider(Entity e, MoveFunction move) {
        super.positionRider(e, move);
        if (e instanceof ReindeerEntity r) {   // as renas olham para a frente do treno
            r.setYRot(getYRot());
            r.setYBodyRot(getYRot());
            r.setYHeadRot(getYRot());
            r.fallDistance = 0;
        } else e.fallDistance = 0;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        Vec3 side = new Vec3(2.0, 0, 0).yRot(-getYRot() * Mth.DEG_TO_RAD);
        Vec3 p = position().add(side);
        return level().noCollision(e, e.getBoundingBox().move(p.subtract(e.position()))) ? p : super.getDismountLocationForPassenger(e);
    }

    // ------------------------------------------------------------------ clique

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean client = level().isClientSide;
        if (player.isSecondaryUseActive() && !stack.is(Items.SHEARS)) {   // bau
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
                level().playSound(null, getX(), getY(), getZ(), ChristmasRegistry.SLEIGH_BELLS.get(), SoundSource.NEUTRAL, 1f, 1.2f);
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
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public float maxUpStep() { return 1.0f; }
    @Override public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }
    @Override protected void checkFallDamage(double y, boolean ground, BlockState s, net.minecraft.core.BlockPos p) { fallDistance = 0; }
    @Override public ItemStack getPickResult() { return new ItemStack(ChristmasRegistry.SLEIGH_ITEM.get()); }

    // ------------------------------------------------------------------ movimento

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x; lerpY = y; lerpZ = z; lerpYRot = yRot; lerpSteps = 10;
    }

    @Override
    public void tick() {
        if (entityData.get(HURT) > 0) entityData.set(HURT, entityData.get(HURT) - 1);
        if (entityData.get(DAMAGE) > 0) entityData.set(DAMAGE, Math.max(0, entityData.get(DAMAGE) - 1));
        super.tick();
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
            if (level().isClientSide) clientInput.accept(this);
            else { inForward = inTurn = 0; inJump = false; }   // sem motorista
            drive();
            move(MoverType.SELF, getDeltaMovement());
        } else {
            if (lerpSteps > 0) { lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, getXRot()); lerpSteps--; }
            if (!level().isClientSide) setDeltaMovement(Vec3.ZERO);
        }
        // visual: inclina para cima/baixo quando voa
        tiltO = tilt;
        double vy = isControlledByLocalInstance() ? getDeltaMovement().y : getY() - yo;
        tilt = Mth.lerp(0.2f, tilt, (float) Mth.clamp(-vy * 60, -25, 25));

        if (!level().isClientSide) entityData.set(FLYING, canFly() && !onGround());
        if (!level().isClientSide && canFly() && !onGround()) {   // o servidor nao expulsa ninguem por "voar"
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
        float fwd = n == 0 ? 0 : inForward, turn = n == 0 ? 0 : inTurn;
        if (turn != 0) setYRot(getYRot() - turn * (3.6f - (float) Math.min(1.5, Math.abs(speed) * 3)));
        double max = SPEED[Math.min(n, 5)] * surface() * (fly && !onGround() ? 1.3 : 1);
        double target = fwd > 0 ? max : fwd < 0 ? -max * 0.25 : 0;
        speed += (target - speed) * (fwd != 0 ? 0.05 : onGround() || !fly ? 0.06 : 0.02);
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        double vy = getDeltaMovement().y;
        if (fly && (fwd != 0 || inJump || !onGround())) {
            double up = fwd > 0 ? -Mth.sin(inPitch * Mth.DEG_TO_RAD) * speed * 1.2 : 0;
            if (inJump) up += 0.2;
            vy = Mth.lerp(0.15, vy, up);
            if (getControllingPassenger() == null) vy = Math.max(vy - 0.02, -0.15);   // sem motorista: desce planando
        } else {
            vy = onGround() ? -0.04 : Math.max(vy - 0.08, -1.5);
            vy *= 0.98;
        }
        setDeltaMovement(dir.scale(speed).add(0, vy, 0));
    }

    // neve e gelo deslizam melhor
    private double surface() {
        if (!onGround()) return 1;
        BlockState s = getBlockStateOn();
        if (s.is(BlockTags.SNOW) || s.is(BlockTags.ICE) || level().getBlockState(blockPosition()).is(net.minecraft.world.level.block.Blocks.SNOW)) return 1.15;
        return 0.8;
    }

    public double speed() { return speed; }

    // velocidade vista por qualquer cliente (quem dirige sabe a sua; os outros medem quanto andou)
    public double visualSpeed() { return isControlledByLocalInstance() ? Math.abs(speed) : new Vec3(getX() - xo, 0, getZ() - zo).length(); }

    private void clientFx() {
        double v = isControlledByLocalInstance() ? Math.abs(speed) : new Vec3(getX() - xo, 0, getZ() - zo).length();
        // arrancou (ou acelerou de novo depois de ir devagar): estalo das redeas
        boolean pushing = isControlledByLocalInstance() ? inForward > 0 && v < SPEED[Math.min(5, reindeer().size())] * 0.6 : v - lastSpeedSeen > 0.015;
        if (pushing && getControllingPassenger() != null && level().getGameTime() - flickAt > 30 && !reindeer().isEmpty()) {
            flickAt = level().getGameTime();
            level().playLocalSound(getX(), getY(), getZ(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 0.7f, 1.6f, false);
        }
        lastSpeedSeen = v;
        if (v > 0.04 && --bellTimer <= 0) {   // sinos tocando conforme anda
            bellTimer = Math.max(3, (int) (12 - v * 22));
            level().playLocalSound(getX(), getY(), getZ(), ChristmasRegistry.SLEIGH_BELLS.get(), SoundSource.NEUTRAL,
                    0.35f + (float) v, 0.9f + random.nextFloat() * 0.3f, false);
        }
        if (canFly() && !onGround() && v > 0.05 && random.nextFloat() < 0.7f) {   // rastro magico voando
            Vec3 back = position().add(new Vec3((random.nextDouble() - 0.5) * 1.2, 0.1, -1.2).yRot(-getYRot() * Mth.DEG_TO_RAD));
            level().addParticle(new DustParticleOptions(new Vector3f(1f, 0.85f, 0.4f), 1.1f), back.x, back.y, back.z, 0, -0.02, 0);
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
