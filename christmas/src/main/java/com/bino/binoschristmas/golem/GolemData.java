package com.bino.binoschristmas.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.animal.SnowGolem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

// Dados salvos de cada Golem de Neve (ficam no arquivo do mundo junto com a entidade).
//   dono      -> quem construiu (nao tem domesticacao: construir ja e o vinculo)
//   modo      -> solto / segue o dono / fica por perto / sentinela / guarda da vila
//   posto     -> ponto que a sentinela protege
//   vila      -> centro da vila que o golem de aldeao protege
//   calor     -> derretimento acumulado (0..100)
public final class GolemData {
    public static final int WILD = 0, FOLLOW = 1, STAY = 2, SENTINEL = 3, VILLAGE = 4;

    @Nullable public UUID owner;
    public int mode;
    @Nullable public BlockPos post;
    @Nullable public BlockPos village;
    public int heat;

    // (nao salvos) relogios da IA
    public long nextBuild, nextPlay, nextIdle, nextGreet, wakeAt, chilledUntil;
    public boolean ownerWasFar = true;

    public GolemData() {}
    private GolemData(Optional<UUID> owner, int mode, Optional<BlockPos> post, Optional<BlockPos> village, int heat, long chilled) {
        this.owner = owner.orElse(null); this.mode = mode; this.post = post.orElse(null); this.village = village.orElse(null);
        this.heat = heat; this.chilledUntil = chilled;
    }

    static final Codec<GolemData> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(d -> Optional.ofNullable(d.owner)),
            Codec.INT.optionalFieldOf("mode", WILD).forGetter(d -> d.mode),
            BlockPos.CODEC.optionalFieldOf("post").forGetter(d -> Optional.ofNullable(d.post)),
            BlockPos.CODEC.optionalFieldOf("village").forGetter(d -> Optional.ofNullable(d.village)),
            Codec.INT.optionalFieldOf("heat", 0).forGetter(d -> d.heat),
            Codec.LONG.optionalFieldOf("chilled", 0L).forGetter(d -> d.chilledUntil)
    ).apply(i, GolemData::new));

    // ------------------------------------------------------------------ registro

    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BinosChristmas.MOD_ID);
    public static final Supplier<AttachmentType<GolemData>> GOLEM = ATTACHMENTS.register("snow_golem",
            () -> AttachmentType.builder(GolemData::new).serialize(CODEC).build());
    // gelo das bolas de neve: vale para qualquer criatura e nao precisa ser salvo
    public static final Supplier<AttachmentType<Freeze.State>> FREEZE = ATTACHMENTS.register("snow_freeze",
            () -> AttachmentType.builder(Freeze.State::new).build());

    public static void register(IEventBus bus) { ATTACHMENTS.register(bus); }

    public static GolemData of(SnowGolem g) { return g.getData(GOLEM); }

    public boolean ownedBy(UUID id) { return owner != null && owner.equals(id); }
}
