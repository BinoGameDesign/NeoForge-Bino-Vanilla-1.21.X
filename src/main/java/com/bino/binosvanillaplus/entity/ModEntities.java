package com.bino.binosvanillaplus.entity;

import com.bino.binosvanillaplus.BinosVanillaMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, BinosVanillaMod.MOD_ID);

    public static final Supplier<EntityType<CyalumeStickEntity>> CYALUME_STICK =
            ENTITY_TYPES.register("cyalume_stick",
                    () -> EntityType.Builder.<CyalumeStickEntity>of(CyalumeStickEntity::new, MobCategory.MISC)
                            .sized(0.25f, 0.25f)        // tamanho da hitbox
                            .clientTrackingRange(4)     // a que distância os outros jogadores a veem
                            .updateInterval(10)         // de quantos em quantos ticks sincroniza a posição
                            .build("cyalume_stick"));

    // noSave() = o jogo nunca grava esta entidade no mundo
    // Cave Goblin (Exploration): um pouco maior que um zumbi bebe; categoria MONSTER so para nascer no escuro das cavernas (nao e hostil)
    public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.goblin.CaveGoblinEntity>> CAVE_GOBLIN =
            ENTITY_TYPES.register("cave_goblin",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.goblin.CaveGoblinEntity>of(com.bino.binosvanillaplus.entity.goblin.CaveGoblinEntity::new, MobCategory.MONSTER)
                            .sized(0.5f, 1.05f)
                            .eyeHeight(0.8f)
                            .clientTrackingRange(8)
                            .build("cave_goblin"));

    // Rato (Exploration): um pouco menor que o coelho; MONSTER so para nascer no escuro das cavernas
    public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.rat.RatEntity>> RAT =
            ENTITY_TYPES.register("rat",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.rat.RatEntity>of(com.bino.binosvanillaplus.entity.rat.RatEntity::new, MobCategory.MONSTER)
                            .sized(0.35f, 0.3f)
                            .eyeHeight(0.22f)
                            .clientTrackingRange(8)
                            .build("rat"));

    // Rato Gigante (Exploration): o modelo do rato, com o atributo SCALE x2,4 (mais ou menos um porco). Agressivo.
    public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.rat.DireRatEntity>> DIRE_RAT =
            ENTITY_TYPES.register("dire_rat",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.rat.DireRatEntity>of(com.bino.binosvanillaplus.entity.rat.DireRatEntity::new, MobCategory.MONSTER)
                            .sized(0.35f, 0.3f)
                            .eyeHeight(0.22f)
                            .clientTrackingRange(8)
                            .build("dire_rat"));

    // King Rat (chefe do covil): base 0,9 x 2,0; com SCALE 1,45 fica do tamanho de um golem de ferro
    public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.rat.KingRatEntity>> KING_RAT =
            ENTITY_TYPES.register("king_rat",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.rat.KingRatEntity>of(com.bino.binosvanillaplus.entity.rat.KingRatEntity::new, MobCategory.MONSTER)
                            .sized(0.9f, 2.0f)
                            .eyeHeight(1.7f)
                            .clientTrackingRange(10)
                            .build("king_rat"));
    // cuspe do King Rat
    public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.rat.KingRatSpitEntity>> KING_RAT_SPIT =
            ENTITY_TYPES.register("king_rat_spit",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.rat.KingRatSpitEntity>of(com.bino.binosvanillaplus.entity.rat.KingRatSpitEntity::new, MobCategory.MISC)
                            .sized(0.4f, 0.4f)
                            .clientTrackingRange(4).updateInterval(10)
                            .build("king_rat_spit"));

    // Mimico revelado (o bau que pula e morde): simples e duplo
    public static final Supplier<EntityType<com.bino.binosvanillaplus.mimic.MimicEntity>> MIMIC =
            ENTITY_TYPES.register("mimic",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.mimic.MimicEntity>of(com.bino.binosvanillaplus.mimic.MimicEntity::new, MobCategory.MONSTER)
                            .sized(0.875f, 0.85f)
                            .eyeHeight(0.6f)
                            .clientTrackingRange(10)
                            .build("mimic"));
    public static final Supplier<EntityType<com.bino.binosvanillaplus.mimic.MimicEntity>> MIMIC_DOUBLE =
            ENTITY_TYPES.register("mimic_double",
                    () -> EntityType.Builder.<com.bino.binosvanillaplus.mimic.MimicEntity>of(com.bino.binosvanillaplus.mimic.MimicEntity::new, MobCategory.MONSTER)
                            .sized(1.6f, 0.85f)
                            .eyeHeight(0.6f)
                            .clientTrackingRange(10)
                            .build("mimic_double"));

    public static final Supplier<EntityType<CompanionAllayEntity>> COMPANION_ALLAY =
            ENTITY_TYPES.register("companion_allay",
                    () -> EntityType.Builder.<CompanionAllayEntity>of(CompanionAllayEntity::new, MobCategory.MISC)
                            .sized(0.35f, 0.6f)       // mesmo tamanho do Allay (o atributo SCALE diminui 30%)
                            .eyeHeight(0.36f)
                            .clientTrackingRange(8)
                            .updateInterval(2)
                            .noSave()
                            .build("companion_allay"));

    // Allay fantasma que fica parado em cima do tumulo (nao e salvo: o tumulo recria quando o chunk carrega)
    public static final Supplier<EntityType<GraveAllayEntity>> GRAVE_ALLAY =
            ENTITY_TYPES.register("grave_allay",
                    () -> EntityType.Builder.<GraveAllayEntity>of(GraveAllayEntity::new, MobCategory.MISC)
                            .sized(0.35f, 0.6f)
                            .eyeHeight(0.36f)
                            .clientTrackingRange(10)
                            .updateInterval(20)
                            .fireImmune()
                            .noSave()
                            .build("grave_allay"));

    // FACTION-OFF // Faccoes: golem de ferro enegrecido (lado pillager) e vingador villager (lado villager)
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.PillagerGolem>> PILLAGER_GOLEM =
            // FACTION-OFF ENTITY_TYPES.register("pillager_golem",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.PillagerGolem>of(com.bino.binosvanillaplus.entity.faction.PillagerGolem::new, MobCategory.MISC)
                            // FACTION-OFF .sized(1.4f, 2.7f)
                            // FACTION-OFF .clientTrackingRange(10)
                            // FACTION-OFF .build("pillager_golem"));
// FACTION-OFF 
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.VillagerGuard>> VILLAGER_GUARD =
            // FACTION-OFF ENTITY_TYPES.register("villager_guard",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.VillagerGuard>of(com.bino.binosvanillaplus.entity.faction.VillagerGuard::new, MobCategory.MONSTER)
                            // FACTION-OFF .sized(0.6f, 1.95f)
                            // FACTION-OFF .passengerAttachments(2.0f)
                            // FACTION-OFF .ridingOffset(-0.6f)
                            // FACTION-OFF .clientTrackingRange(8)
                            // FACTION-OFF .build("villager_guard"));
// FACTION-OFF 
    // FACTION-OFF // Faccoes, etapa 2 (mesmos tamanhos dos mobs do jogo em que se baseiam)
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.VillagerMage>> VILLAGER_MAGE =
            // FACTION-OFF ENTITY_TYPES.register("villager_mage",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.VillagerMage>of(com.bino.binosvanillaplus.entity.faction.VillagerMage::new, MobCategory.MONSTER)
                            // FACTION-OFF .sized(0.6f, 1.95f).passengerAttachments(2.0f).ridingOffset(-0.6f).clientTrackingRange(8)
                            // FACTION-OFF .build("villager_mage"));
// FACTION-OFF 
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.VillagerVex>> VILLAGER_VEX =
            // FACTION-OFF ENTITY_TYPES.register("villager_vex",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.VillagerVex>of(com.bino.binosvanillaplus.entity.faction.VillagerVex::new, MobCategory.MONSTER)
                            // FACTION-OFF .fireImmune().sized(0.4f, 0.8f).eyeHeight(0.51875f).passengerAttachments(0.7375f).ridingOffset(0.04f).clientTrackingRange(8)
                            // FACTION-OFF .build("villager_vex"));
// FACTION-OFF 
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.VillagerWitch>> VILLAGER_WITCH =
            // FACTION-OFF ENTITY_TYPES.register("villager_witch",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.VillagerWitch>of(com.bino.binosvanillaplus.entity.faction.VillagerWitch::new, MobCategory.MONSTER)
                            // FACTION-OFF .sized(0.6f, 1.95f).eyeHeight(1.62f).passengerAttachments(2.2625f).clientTrackingRange(8)
                            // FACTION-OFF .build("villager_witch"));
// FACTION-OFF 
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.VillagerRavager>> VILLAGER_RAVAGER =
            // FACTION-OFF ENTITY_TYPES.register("villager_ravager",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.VillagerRavager>of(com.bino.binosvanillaplus.entity.faction.VillagerRavager::new, MobCategory.MONSTER)
                            // FACTION-OFF .sized(1.95f, 2.2f).passengerAttachments(new net.minecraft.world.phys.Vec3(0.0, 2.2625, -0.0625)).clientTrackingRange(10)
                            // FACTION-OFF .build("villager_ravager"));
// FACTION-OFF 
    // FACTION-OFF public static final Supplier<EntityType<com.bino.binosvanillaplus.entity.faction.PillagerSmuggler>> PILLAGER_SMUGGLER =
            // FACTION-OFF ENTITY_TYPES.register("pillager_smuggler",
                    // FACTION-OFF () -> EntityType.Builder.<com.bino.binosvanillaplus.entity.faction.PillagerSmuggler>of(com.bino.binosvanillaplus.entity.faction.PillagerSmuggler::new, MobCategory.CREATURE)
                            // FACTION-OFF .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10)
                            // FACTION-OFF .build("pillager_smuggler"));

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}