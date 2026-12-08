package com.bino.binoschristmas.lights;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// No do pisca-pisca: fica preso numa cerca, muro, grade ou na face de um bloco solido.
// Cada cabo e guardado so no no onde ele comecou (out); o no da outra ponta so lembra quem chega nele (in).
public class LightsKnotEntity extends Entity {
    public static final double MAX_LENGTH = 24;   // cabo mais comprido possivel (blocos)
    public static final int MODES = 5;            // alternado, fixo, corrida, cintilante, respirando
    static final double HALF = 0.15625;           // metade da altura da caixa: o cabo sai do meio do no

    private static final EntityDataAccessor<CompoundTag> LINKS = SynchedEntityData.defineId(LightsKnotEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(LightsKnotEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> ANCHOR = SynchedEntityData.defineId(LightsKnotEntity.class, EntityDataSerializers.BLOCK_POS);   // o cliente precisa saber o bloco (textura do "bloco" do no)
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(LightsKnotEntity.class, EntityDataSerializers.INT);

    public record Link(UUID id, Vec3 to, int color) {}

    // cores do corante: 0 = colorido (original), 1 vermelho, 2 amarelo, 3 verde, 4 azul, 5 branco
    public static final int LIGHT_LEVEL = 12;      // luz de verdade no mundo (aparece com shaders): um bloco de luz invisivel
    static final double LIGHT_STEP = 2.0;          // um a cada 2 blocos de cabo

    private BlockPos anchor = BlockPos.ZERO;
    private Direction face;   // null = no poste (cerca/muro/grade)
    private final List<Link> out = new ArrayList<>();
    private final Set<UUID> in = new HashSet<>();
    private final Set<BlockPos> lights = new HashSet<>();   // blocos de luz que este no colocou (servidor)

    // lado do cliente: cabos ja calculados (os nos nunca se mexem)
    private List<Catenary> curves = List.of();
    private int[] colors = new int[0];

    public LightsKnotEntity(EntityType<? extends LightsKnotEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static LightsKnotEntity create(Level level, BlockPos anchor, Direction face) {
        LightsKnotEntity k = new LightsKnotEntity(ChristmasRegistry.LIGHTS_KNOT.get(), level);
        k.anchor = anchor.immutable();
        k.entityData.set(ANCHOR, k.anchor);
        k.face = face;
        Vec3 p = attachPoint(anchor, face);
        k.setPos(p.x, p.y - HALF, p.z);
        return k;
    }

    // onde o cabo prende: no meio da cerca, ou um pouco para fora da face do bloco
    public static Vec3 attachPoint(BlockPos pos, Direction face) {
        Vec3 c = Vec3.atCenterOf(pos);
        if (face == null) return c.add(0, 0.2, 0);
        return c.add(face.getStepX() * 0.56, face.getStepY() * 0.56, face.getStepZ() * 0.56);
    }

    // da para prender aqui? (poste = cerca, muro ou grade; senao face cheia de um bloco)
    public static boolean isPost(BlockState s) {
        return s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS) || s.getBlock() instanceof IronBarsBlock;
    }

    public Vec3 attach() { return position().add(0, HALF, 0); }
    public BlockPos anchor() { return level().isClientSide ? entityData.get(ANCHOR) : anchor; }
    public Direction face() { return face; }
    public List<Link> links() { return out; }
    public boolean hasIncoming() { return !in.isEmpty(); }
    public int holderId() { return entityData.get(HOLDER); }
    public int mode() { return entityData.get(MODE); }
    public List<Catenary> curves() { return curves; }
    public int colorOf(int i) { return i < colors.length ? colors[i] : 0; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(LINKS, new CompoundTag());
        b.define(HOLDER, -1);
        b.define(MODE, 0);
        b.define(ANCHOR, BlockPos.ZERO);
    }

    // ------------------------------------------------------------------ cabos

    public boolean linkedTo(LightsKnotEntity o) {
        for (Link l : out) if (l.id.equals(o.getUUID())) return true;
        for (Link l : o.out) if (l.id.equals(getUUID())) return true;
        return false;
    }

    void addLink(LightsKnotEntity to) {
        out.add(new Link(to.getUUID(), to.attach(), 0));
        to.in.add(getUUID());
        sync();
    }

    void setHolder(int id) { entityData.set(HOLDER, id); }

    public void cycleMode() { entityData.set(MODE, (mode() + 1) % MODES); }

    private void sync() {
        ListTag list = new ListTag();
        for (Link l : out) {
            CompoundTag t = new CompoundTag();
            t.putDouble("x", l.to.x); t.putDouble("y", l.to.y); t.putDouble("z", l.to.z);
            t.putInt("c", l.color);
            list.add(t);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("o", list);
        entityData.set(LINKS, tag);
        updateLights();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == LINKS && level().isClientSide) {
            List<Catenary> c = new ArrayList<>();
            ListTag list = entityData.get(LINKS).getList("o", Tag.TAG_COMPOUND);
            Vec3 from = attach();
            int[] cols = new int[list.size()];
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                c.add(new Catenary(from, new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"))));
                cols[i] = t.getInt("c");
            }
            curves = c;
            colors = cols;
        }
    }

    private static LightsKnotEntity find(Level level, UUID id) {
        return level instanceof ServerLevel sl && sl.getEntity(id) instanceof LightsKnotEntity k ? k : null;
    }

    // pinta o cabo i (ou todos com i = -1)
    public void dye(int i, int color) {
        for (int k = 0; k < out.size(); k++)
            if (i < 0 || k == i) out.set(k, new Link(out.get(k).id, out.get(k).to, color));
        sync();
    }

    // pinta tudo que encosta neste no (os cabos que saem e os que chegam)
    public void dyeAll(int color) {
        dye(-1, color);
        for (UUID id : in) {
            LightsKnotEntity o = find(level(), id);
            if (o == null) continue;
            for (int k = 0; k < o.out.size(); k++) if (o.out.get(k).id.equals(getUUID())) o.dye(k, color);
        }
    }

    // ------------------------------------------------------------------ luz de verdade (blocos de luz invisiveis ao longo do cabo)

    private void updateLights() {
        if (level().isClientSide || tickCount == 0) return;   // ainda carregando do save: faz no 1o tick
        Set<BlockPos> want = new HashSet<>();
        Vec3 from = attach();
        for (Link l : out) {
            Catenary c = new Catenary(from, l.to);
            for (double d = LIGHT_STEP * 0.5; d < c.total; d += LIGHT_STEP) want.add(BlockPos.containing(c.at(d).add(0, -0.2, 0)));
        }
        for (BlockPos p : List.copyOf(lights)) if (!want.contains(p)) { removeLight(p); lights.remove(p); }
        for (BlockPos p : want) if (placeLight(p)) lights.add(p);
    }

    private boolean placeLight(BlockPos p) {
        if (!level().isLoaded(p)) return lights.contains(p);
        BlockState s = level().getBlockState(p);
        if (s.is(Blocks.LIGHT)) return true;
        boolean water = s.is(Blocks.WATER) && s.getFluidState().isSource();
        if (!s.isAir() && !water) return false;
        level().setBlock(p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, LIGHT_LEVEL).setValue(BlockStateProperties.WATERLOGGED, water), 3);
        return true;
    }

    private void removeLight(BlockPos p) {
        if (!level().isLoaded(p)) return;
        BlockState s = level().getBlockState(p);
        if (s.is(Blocks.LIGHT)) level().setBlock(p, s.getValue(BlockStateProperties.WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
    }

    private void clearLights() {
        for (BlockPos p : lights) removeLight(p);
        lights.clear();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason.shouldDestroy()) clearLights();
        super.remove(reason);
    }

    // tira um cabo daqui (e da outra ponta). drop = devolve o pisca-pisca
    void removeLinkTo(UUID id, boolean drop) {
        if (out.removeIf(l -> l.id.equals(id))) {
            if (drop) dropLights(1);
            sync();
        }
    }

    // arranca o no inteiro: todos os cabos caem como item
    public void breakAll(boolean drop) {
        if (level().isClientSide) return;
        int n = 0;
        for (Link l : out) {
            LightsKnotEntity o = find(level(), l.id);
            if (o != null) { o.in.remove(getUUID()); o.discardIfEmpty(); }
            n++;
        }
        for (UUID id : in) {
            LightsKnotEntity o = find(level(), id);
            if (o != null) { o.removeLinkTo(getUUID(), false); o.discardIfEmpty(); }
            n++;
        }
        out.clear();
        in.clear();
        if (drop && n > 0) dropLights(n);
        LightsServer.dropPendingOf(this);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.LEASH_KNOT_BREAK, SoundSource.BLOCKS, 1f, 1.3f);
        discard();
    }

    void discardIfEmpty() {
        if (out.isEmpty() && in.isEmpty() && holderId() == -1) discard();
    }

    private void dropLights(int n) {
        spawnAtLocation(new ItemStack(ChristmasRegistry.CHRISTMAS_LIGHTS.get(), n), 0.1f);
    }

    // ------------------------------------------------------------------ mundo

    @Override
    public void tick() {
        // nao anda, nao cai: so confere de vez em quando se o bloco ainda esta la e se as outras pontas existem
        if (!level().isClientSide && tickCount == 1) updateLights();
        if (level().isClientSide || tickCount % 40 != 0) return;
        BlockState s = level().getBlockState(anchor);
        boolean ok = face == null ? isPost(s) : s.isFaceSturdy(level(), anchor, face);
        if (!ok) { breakAll(true); return; }
        // quem segurava o cabo sumiu (trocou de dimensao, caiu do servidor): solta
        if (holderId() != -1 && !(level().getEntity(holderId()) instanceof Player)) setHolder(-1);
        // cabo que aponta para um no que nao existe mais (a outra ponta carregada e sem o no): cai
        for (Link l : List.copyOf(out)) {
            if (level().isLoaded(BlockPos.containing(l.to)) && find(level(), l.id) == null
                    && level().getEntitiesOfClass(LightsKnotEntity.class, new AABB(l.to, l.to).inflate(0.3), k -> k.getUUID().equals(l.id)).isEmpty()) {
                removeLinkTo(l.id, true);
            }
        }
        if (tickCount % 200 == 0) { discardIfEmpty(); updateLights(); }   // repoe luzes (pedaco que carregou depois, bloco tirado)
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level().isClientSide) {
            boolean ours = stack.is(ChristmasRegistry.CHRISTMAS_LIGHTS.get()) || stack.is(Items.SHEARS) || stack.isEmpty() || LightsServer.dyeColor(stack) >= 0;
            return ours ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        return LightsServer.interactKnot(player, hand, this);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return false;
        if (!level().isClientSide && isAlive()) {
            boolean creative = source.getEntity() instanceof Player p && p.getAbilities().instabuild;
            breakAll(!creative);
        }
        return true;
    }

    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 128 * 128; }

    // a caixa usada para decidir se desenha: inclui os cabos inteiros (senao o cabo some quando o no sai da tela)
    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = getBoundingBox();
        for (Catenary c : curves) {
            box = box.minmax(new AABB(c.a, c.b).inflate(0.2).expandTowards(0, -c.total * 0.2, 0));
        }
        return box;
    }

    // ------------------------------------------------------------------ salvar

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        anchor = new BlockPos(tag.getInt("AX"), tag.getInt("AY"), tag.getInt("AZ"));
        entityData.set(ANCHOR, anchor);
        face = tag.contains("Face") ? Direction.from3DDataValue(tag.getInt("Face")) : null;
        entityData.set(MODE, tag.getInt("Mode") % MODES);
        out.clear();
        ListTag o = tag.getList("Out", Tag.TAG_COMPOUND);
        for (int i = 0; i < o.size(); i++) {
            CompoundTag t = o.getCompound(i);
            out.add(new Link(t.getUUID("Id"), new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z")), t.getInt("C")));
        }
        in.clear();
        ListTag n = tag.getList("In", Tag.TAG_COMPOUND);
        for (int i = 0; i < n.size(); i++) in.add(n.getCompound(i).getUUID("Id"));
        lights.clear();
        for (long l : tag.getLongArray("Lights")) lights.add(BlockPos.of(l));
        sync();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("AX", anchor.getX()); tag.putInt("AY", anchor.getY()); tag.putInt("AZ", anchor.getZ());
        if (face != null) tag.putInt("Face", face.get3DDataValue());
        tag.putInt("Mode", mode());
        ListTag o = new ListTag();
        for (Link l : out) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", l.id); t.putDouble("X", l.to.x); t.putDouble("Y", l.to.y); t.putDouble("Z", l.to.z); t.putInt("C", l.color);
            o.add(t);
        }
        tag.put("Out", o);
        ListTag n = new ListTag();
        for (UUID id : in) { CompoundTag t = new CompoundTag(); t.putUUID("Id", id); n.add(t); }
        tag.put("In", n);
        tag.putLongArray("Lights", lights.stream().mapToLong(BlockPos::asLong).toArray());
    }
}
