package com.bino.binosvanillaplus.block.entity;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.block.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BinosVanillaMod.MOD_ID);

    public static final Supplier<BlockEntityType<RopeBlockEntity>> ROPE = BLOCK_ENTITIES.register("rope",
            () -> BlockEntityType.Builder.of(RopeBlockEntity::new, ModBlocks.ROPE.get()).build(null));

    public static final Supplier<BlockEntityType<com.bino.binosvanillaplus.backpack.BackpackBlockEntity>> BACKPACK = BLOCK_ENTITIES.register("backpack",
            () -> BlockEntityType.Builder.of(com.bino.binosvanillaplus.backpack.BackpackBlockEntity::new, ModBlocks.BACKPACK.get()).build(null));

    public static final Supplier<BlockEntityType<GraveBlockEntity>> GRAVE = BLOCK_ENTITIES.register("grave",
            () -> BlockEntityType.Builder.of(GraveBlockEntity::new, ModBlocks.GRAVE.get()).build(null));

    public static final Supplier<BlockEntityType<DynamiteBlockEntity>> DYNAMITE = BLOCK_ENTITIES.register("dynamite",
            () -> BlockEntityType.Builder.of(DynamiteBlockEntity::new, ModBlocks.DYNAMITE.get()).build(null));

    public static final Supplier<BlockEntityType<CameraTripodBlockEntity>> CAMERA_TRIPOD = BLOCK_ENTITIES.register("camera_tripod",
            () -> BlockEntityType.Builder.of(CameraTripodBlockEntity::new, ModBlocks.CAMERA_TRIPOD.get()).build(null));

    public static final Supplier<BlockEntityType<RatTrapBlockEntity>> RAT_TRAP = BLOCK_ENTITIES.register("rat_trap",
            () -> BlockEntityType.Builder.of(RatTrapBlockEntity::new, ModBlocks.RAT_TRAP.get()).build(null));

    public static final Supplier<BlockEntityType<CageBlockEntity>> CAGE = BLOCK_ENTITIES.register("cage",
            () -> BlockEntityType.Builder.of(CageBlockEntity::new, ModBlocks.CAGE.get()).build(null));

    public static final Supplier<BlockEntityType<com.bino.binosvanillaplus.entity.rat.KingRatNestBlockEntity>> KING_RAT_NEST = BLOCK_ENTITIES.register("king_rat_nest",
            () -> BlockEntityType.Builder.of(com.bino.binosvanillaplus.entity.rat.KingRatNestBlockEntity::new, ModBlocks.KING_RAT_NEST.get()).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }
}
