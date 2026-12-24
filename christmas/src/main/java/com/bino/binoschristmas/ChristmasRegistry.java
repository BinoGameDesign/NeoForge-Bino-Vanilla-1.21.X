package com.bino.binoschristmas;

import com.bino.binoschristmas.cane.CandyBallEntity;
import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.cane.GingerbreadEffect;
import com.bino.binoschristmas.lights.LightsItem;
import com.bino.binoschristmas.lights.LightsKnotEntity;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.bino.binoschristmas.reindeer.RudolphEggItem;
import com.bino.binoschristmas.sleigh.SleighEntity;
import com.bino.binoschristmas.sleigh.SleighItem;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import com.bino.binoschristmas.hat.SantaHatItem;
import com.bino.binoschristmas.present.PresentBlock;
import com.bino.binoschristmas.present.PresentBlockEntity;
import com.bino.binoschristmas.present.PresentItem;
import com.bino.binoschristmas.present.Wrap;
import com.bino.binoschristmas.tree.StarBlock;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Todos os registros do Christmas+
public final class ChristmasRegistry {
    private ChristmasRegistry() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BinosChristmas.MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, BinosChristmas.MOD_ID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, BinosChristmas.MOD_ID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BinosChristmas.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BinosChristmas.MOD_ID);
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, BinosChristmas.MOD_ID);
    public static final DeferredRegister<ArmorMaterial> ARMOR = DeferredRegister.create(Registries.ARMOR_MATERIAL, BinosChristmas.MOD_ID);
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, BinosChristmas.MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, BinosChristmas.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BinosChristmas.MOD_ID);

    // ------------------------------------------------------------------ itens
    // pisca-pisca: cada conexao gasta 1
    public static final DeferredItem<LightsItem> CHRISTMAS_LIGHTS = ITEMS.register("christmas_lights",
            () -> new LightsItem(new Item.Properties().stacksTo(64)));
    // bengala doce: um pouco mais fraca que a espada de diamante (6,5 contra 7), drop do Krampus
    public static final DeferredItem<CandyCaneItem> CANDY_CANE = ITEMS.register("candy_cane",
            () -> new CandyCaneItem(CandyCaneItem.TIER, new Item.Properties()
                    .attributes(SwordItem.createAttributes(CandyCaneItem.TIER, 3, -2.4f))
                    .rarity(net.minecraft.world.item.Rarity.EPIC)));

    // ------------------------------------------------------------------ entidades
    public static final DeferredHolder<EntityType<?>, EntityType<LightsKnotEntity>> LIGHTS_KNOT = ENTITIES.register("lights_knot",
            () -> EntityType.Builder.<LightsKnotEntity>of(LightsKnotEntity::new, MobCategory.MISC)
                    .sized(0.3125f, 0.3125f).clientTrackingRange(10).updateInterval(10).build("lights_knot"));
    public static final DeferredHolder<EntityType<?>, EntityType<CandyBallEntity>> CANDY_BALL = ENTITIES.register("candy_ball",
            () -> EntityType.Builder.<CandyBallEntity>of(CandyBallEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(8).updateInterval(1).build("candy_ball"));

    // renas (adultas: 0,9 x 1,5; filhotes ficam com metade pelo jogo)
    public static final DeferredHolder<EntityType<?>, EntityType<ReindeerEntity>> REINDEER = ENTITIES.register("reindeer",
            () -> EntityType.Builder.<ReindeerEntity>of(ReindeerEntity::new, MobCategory.CREATURE)
                    .sized(0.9f, 1.5f).eyeHeight(1.45f).clientTrackingRange(10).build("reindeer"));
    // treno: 4 lugares, bau, ate 5 renas
    public static final DeferredHolder<EntityType<?>, EntityType<SleighEntity>> SLEIGH = ENTITIES.register("sleigh",
            () -> EntityType.Builder.<SleighEntity>of(SleighEntity::new, MobCategory.MISC)
                    .sized(2.5f, 1.3f).clientTrackingRange(10).build("sleigh"));   // modelo 1,6x (SleighEntity.SCALE), 1,3x mais largo

    // (07/12) biscoito de gengibre como mob (so pelo ovo)
    public static final DeferredHolder<EntityType<?>, EntityType<com.bino.binoschristmas.cookie.GingerbreadManEntity>> GINGERBREAD_MAN = ENTITIES.register("gingerbread_man",
            () -> EntityType.Builder.<com.bino.binoschristmas.cookie.GingerbreadManEntity>of(com.bino.binoschristmas.cookie.GingerbreadManEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.1f).eyeHeight(0.95f).clientTrackingRange(8).build("gingerbread_man"));
    public static final DeferredItem<DeferredSpawnEggItem> GINGERBREAD_MAN_SPAWN_EGG = ITEMS.register("gingerbread_man_spawn_egg",
            () -> new DeferredSpawnEggItem(GINGERBREAD_MAN, 0xFFFFFF, 0xFFFFFF,   // branco: o png ja tem as cores (o jogo pinta o ovo com essas cores)
                 new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> REINDEER_SPAWN_EGG = ITEMS.register("reindeer_spawn_egg",
            () -> new DeferredSpawnEggItem(REINDEER, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));   // branco: as cores vem do png
    public static final DeferredItem<RudolphEggItem> RUDOLPH_SPAWN_EGG = ITEMS.register("rudolph_spawn_egg",
            () -> new RudolphEggItem(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final DeferredItem<SleighItem> SLEIGH_ITEM = ITEMS.register("sleigh",
            () -> new SleighItem(new Item.Properties().stacksTo(1)));

    // ------------------------------------------------------------------ Krampus (23/12): chefe, bola de neve gigante e o cranio que chama ele
    public static final DeferredHolder<EntityType<?>, EntityType<com.bino.binoschristmas.krampus.KrampusEntity>> KRAMPUS = ENTITIES.register("krampus",
            () -> EntityType.Builder.<com.bino.binoschristmas.krampus.KrampusEntity>of(com.bino.binoschristmas.krampus.KrampusEntity::new, MobCategory.MONSTER)
                    .sized(2.6f, 3.6f).eyeHeight(3.0f).clientTrackingRange(10).updateInterval(1).build("krampus"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.bino.binoschristmas.krampus.KrampusSnowball>> KRAMPUS_SNOWBALL = ENTITIES.register("krampus_snowball",
            () -> EntityType.Builder.<com.bino.binoschristmas.krampus.KrampusSnowball>of(com.bino.binoschristmas.krampus.KrampusSnowball::new, MobCategory.MISC)
                    .sized(1.1f, 1.1f).clientTrackingRange(8).updateInterval(1).build("krampus_snowball"));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.krampus.RudolphSkullBlock> RUDOLPH_SKULL = BLOCKS.register("rudolph_skull",
            () -> new com.bino.binoschristmas.krampus.RudolphSkullBlock(BlockBehaviour.Properties.of().strength(1f).sound(SoundType.BONE_BLOCK).noOcclusion()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));
    public static final DeferredItem<BlockItem> RUDOLPH_SKULL_ITEM = ITEMS.registerSimpleBlockItem("rudolph_skull", RUDOLPH_SKULL,
            new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).stacksTo(16));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.bino.binoschristmas.krampus.RudolphSkullBlock.Entity>> RUDOLPH_SKULL_BE = BLOCK_ENTITIES.register("rudolph_skull",
            () -> BlockEntityType.Builder.of(com.bino.binoschristmas.krampus.RudolphSkullBlock.Entity::new, RUDOLPH_SKULL.get()).build(null));
    public static final DeferredHolder<SoundEvent, SoundEvent> KRAMPUS_AMBIENT = sound("krampus.ambient"), KRAMPUS_HURT = sound("krampus.hurt"), KRAMPUS_STEP = sound("krampus.step"),
            KRAMPUS_ROAR = sound("krampus.roar"), KRAMPUS_SWING = sound("krampus.swing"), KRAMPUS_SLAM = sound("krampus.slam"), KRAMPUS_DASH = sound("krampus.dash"),
            KRAMPUS_CHAIN = sound("krampus.chain"), KRAMPUS_BELLS = sound("krampus.bells"), KRAMPUS_BURST = sound("krampus.burst"), KRAMPUS_THROW = sound("krampus.throw"),
            KRAMPUS_HOOK = sound("krampus.hook"), KRAMPUS_CRACK = sound("krampus.crack"), KRAMPUS_CREAK = sound("krampus.creak"), KRAMPUS_WIND = sound("krampus.wind");

    // ------------------------------------------------------------------ sons (por enquanto apontam para sons do proprio jogo: sounds.json)
    // (07/12) sons da bengala doce feitos pelo Bino (sounds/cane/*.ogg)
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_CHARGE = sound("cane.charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_THROW = sound("cane.throw");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_FLIGHT = sound("cane.flight");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_IMPACT = sound("cane.impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_SWEET = sound("cane.sweet");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_HIT = sound("cane.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANE_HIT_SPECIAL = sound("cane.hit_special");
    // (07/12) biscoito de gengibre: falas do Bino com voz de biscoito (sounds/cookie/*.ogg)
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_STEP = sound("cookie.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_JUMP = sound("cookie.jump");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_LAND = sound("cookie.land");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_IDLE = sound("cookie.idle");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_PANIC = sound("cookie.panic");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_PANIC_2 = sound("cookie.panic_2");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_FALL = sound("cookie.fall");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_HURT = sound("cookie.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_DEATH = sound("cookie.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOKIE_REVERT = sound("cookie.revert");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_AMBIENT = sound("reindeer.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_HURT = sound("reindeer.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_DEATH = sound("reindeer.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_STEP_SNOW = sound("reindeer.step_snow");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_SNORT = sound("reindeer.snort");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_RUT = sound("reindeer.rut");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_CLASH = sound("reindeer.clash");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINDEER_CLICK = sound("reindeer.click");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUDOLPH_CHIME = sound("rudolph.chime");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLEIGH_BELLS = sound("sleigh.bells");
    // (24/12) sons do treno (gerados por tools/sounds/gen_sleigh_sfx.py)
    public static final DeferredHolder<SoundEvent, SoundEvent> SLEIGH_SLIDE_SNOW = sound("sleigh.slide_snow"), SLEIGH_SLIDE_GROUND = sound("sleigh.slide_ground"),
            SLEIGH_WIND = sound("sleigh.wind"), SLEIGH_TAKEOFF = sound("sleigh.takeoff"), SLEIGH_LAND = sound("sleigh.land"), SLEIGH_BUMP = sound("sleigh.bump");
    public static final DeferredHolder<SoundEvent, SoundEvent> VILLAGER_MERRY_CHRISTMAS = sound("villager.merry_christmas");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(BinosChristmas.id(name)));
    }

    // ------------------------------------------------------------------ toca de Natal
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SANTA_MATERIAL = ARMOR.register("santa_hat", () -> new ArmorMaterial(
            java.util.Map.of(ArmorItem.Type.HELMET, 1, ArmorItem.Type.CHESTPLATE, 0, ArmorItem.Type.LEGGINGS, 0, ArmorItem.Type.BOOTS, 0, ArmorItem.Type.BODY, 0),
            15, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(Items.RED_WOOL),
            java.util.List.of(new ArmorMaterial.Layer(BinosChristmas.id("santa_hat"))), 0f, 0f));
    public static final DeferredItem<SantaHatItem> SANTA_HAT = ITEMS.register("santa_hat",
            () -> new SantaHatItem(SANTA_MATERIAL, new Item.Properties().durability(ArmorItem.Type.HELMET.getDurability(6))));

    // ------------------------------------------------------------------ arvore de Natal (folhas decoradas e estrela; as duas emitem luz)
    public static final net.neoforged.neoforge.registries.DeferredBlock<LeavesBlock> CHRISTMAS_LEAVES = BLOCKS.register("christmas_leaves",
            () -> new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LEAVES).lightLevel(s -> 10)));
    public static final net.neoforged.neoforge.registries.DeferredBlock<StarBlock> CHRISTMAS_STAR = BLOCKS.register("christmas_star",
            () -> new StarBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.AMETHYST).lightLevel(s -> 15).noOcclusion()));
    public static final DeferredItem<BlockItem> CHRISTMAS_LEAVES_ITEM = ITEMS.registerSimpleBlockItem("christmas_leaves", CHRISTMAS_LEAVES);
    public static final DeferredItem<BlockItem> CHRISTMAS_STAR_ITEM = ITEMS.registerSimpleBlockItem("christmas_star", CHRISTMAS_STAR);

    // ------------------------------------------------------------------ folhas caidas (14/12)
    public static final DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, BinosChristmas.MOD_ID);
    public static final DeferredHolder<net.minecraft.core.particles.ParticleType<?>, net.minecraft.core.particles.SimpleParticleType> FALLING_LEAF =
            PARTICLES.register("falling_leaf", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    // (14/12) lareira: foguinho (no lugar da chama do jogo) e faiscas dos estalos
    public static final DeferredHolder<net.minecraft.core.particles.ParticleType<?>, net.minecraft.core.particles.SimpleParticleType> FIREPLACE_FLAME =
            PARTICLES.register("fireplace_flame", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    public static final DeferredHolder<net.minecraft.core.particles.ParticleType<?>, net.minecraft.core.particles.SimpleParticleType> FIREPLACE_SPARK =
            PARTICLES.register("fireplace_spark", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.leaves.FallenLeavesBlock> FALLEN_LEAVES = BLOCKS.register("fallen_leaves",
            () -> new com.bino.binoschristmas.leaves.FallenLeavesBlock(BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.PLANT)
                    .noCollission().instabreak().sound(SoundType.AZALEA_LEAVES).noOcclusion().replaceable()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY).randomTicks()));

    // (16/12) pingente de gelo: forma em beiradas nas nevascas e cai como a estalactite
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.icicle.IcicleBlock> ICICLE = BLOCKS.register("icicle",
            () -> new com.bino.binoschristmas.icicle.IcicleBlock(BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.ICE)
                    .noCollission().strength(0.2f).sound(SoundType.GLASS).noOcclusion().noLootTable().randomTicks()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));

    // (16/12) neve acumulada (forma nas nevascas, derrete com calor) e gelo em estados (fino, novo, firme)
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.ice.DriftSnowBlock> DRIFT_SNOW = BLOCKS.register("drift_snow",
            () -> new com.bino.binoschristmas.ice.DriftSnowBlock(BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.SNOW_BLOCK).randomTicks()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.ice.StageIceBlock> THIN_ICE = BLOCKS.register("thin_ice",
            () -> new com.bino.binoschristmas.ice.StageIceBlock(iceProps(0.1f), 0));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.ice.StageIceBlock> FRESH_ICE = BLOCKS.register("fresh_ice",
            () -> new com.bino.binoschristmas.ice.StageIceBlock(iceProps(0.3f), 1));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.ice.StageIceBlock> FIRM_ICE = BLOCKS.register("firm_ice",
            () -> new com.bino.binoschristmas.ice.StageIceBlock(iceProps(0.45f), 2));
    private static BlockBehaviour.Properties iceProps(float strength) {
        return BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.ICE).strength(strength).noLootTable();
    }

    // ------------------------------------------------------------------ presentes
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Wrap>> WRAP = COMPONENTS.register("wrap",
            () -> DataComponentType.<Wrap>builder().persistent(Wrap.CODEC).networkSynchronized(Wrap.STREAM).build());
    public static final net.neoforged.neoforge.registries.DeferredBlock<PresentBlock> PRESENT = BLOCKS.register("present",
            () -> new PresentBlock(BlockBehaviour.Properties.of().strength(0.4f).sound(SoundType.WOOL).noOcclusion()));
    public static final DeferredItem<PresentItem> PRESENT_ITEM = ITEMS.register("present",
            () -> new PresentItem(PRESENT.get(), new Item.Properties().stacksTo(1)));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PresentBlockEntity>> PRESENT_BE = BLOCK_ENTITIES.register("present",
            () -> BlockEntityType.Builder.of(PresentBlockEntity::new, PRESENT.get()).build(null));

    // ------------------------------------------------------------------ chamine (08/12): lareira + tubos + topo
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.chimney.FireplaceBlock> FIREPLACE = BLOCKS.register("fireplace",
            () -> new com.bino.binoschristmas.chimney.FireplaceBlock(BlockBehaviour.Properties.of().strength(2f, 6f).requiresCorrectToolForDrops()
                    .sound(SoundType.STONE).noOcclusion().lightLevel(s -> s.getValue(com.bino.binoschristmas.chimney.FireplaceBlock.LIT) ? 13 : 0)));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.chimney.ChimneyPipeBlock> CHIMNEY_PIPE = BLOCKS.register("chimney_pipe",
            () -> new com.bino.binoschristmas.chimney.ChimneyPipeBlock(BlockBehaviour.Properties.of().strength(2f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<com.bino.binoschristmas.chimney.ChimneyTopBlock> CHIMNEY_TOP = BLOCKS.register("chimney_top",
            () -> new com.bino.binoschristmas.chimney.ChimneyTopBlock(BlockBehaviour.Properties.of().strength(2f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion()));
    public static final DeferredItem<BlockItem> FIREPLACE_ITEM = ITEMS.registerSimpleBlockItem("fireplace", FIREPLACE);
    public static final DeferredItem<BlockItem> CHIMNEY_PIPE_ITEM = ITEMS.registerSimpleBlockItem("chimney_pipe", CHIMNEY_PIPE);
    public static final DeferredItem<BlockItem> CHIMNEY_TOP_ITEM = ITEMS.registerSimpleBlockItem("chimney_top", CHIMNEY_TOP);
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.bino.binoschristmas.chimney.FireplaceBlockEntity>> FIREPLACE_BE = BLOCK_ENTITIES.register("fireplace",
            () -> BlockEntityType.Builder.of(com.bino.binoschristmas.chimney.FireplaceBlockEntity::new, FIREPLACE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.bino.binoschristmas.chimney.ChimneyPipeBlockEntity>> CHIMNEY_PIPE_BE = BLOCK_ENTITIES.register("chimney_pipe",
            () -> BlockEntityType.Builder.of(com.bino.binoschristmas.chimney.ChimneyPipeBlockEntity::new, CHIMNEY_PIPE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.bino.binoschristmas.chimney.ChimneyTopBlockEntity>> CHIMNEY_TOP_BE = BLOCK_ENTITIES.register("chimney_top",
            () -> BlockEntityType.Builder.of(com.bino.binoschristmas.chimney.ChimneyTopBlockEntity::new, CHIMNEY_TOP.get()).build(null));

    // tear da caixa de presente
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<com.bino.binoschristmas.present.PresentLoomMenu>> PRESENT_LOOM =
            MENUS.register("present_loom", () -> new net.minecraft.world.inventory.MenuType<>(com.bino.binoschristmas.present.PresentLoomMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    // ------------------------------------------------------------------ efeito
    public static final DeferredHolder<MobEffect, GingerbreadEffect> GINGERBREAD = EFFECTS.register("gingerbread", GingerbreadEffect::new);

    // ------------------------------------------------------------------ aba do criativo
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("christmas", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.binoschristmas"))
            .icon(() -> CANDY_CANE.get().getDefaultInstance())
            .displayItems((params, out) -> {
                out.accept(CHRISTMAS_LIGHTS.get());
                out.accept(CANDY_CANE.get());
                out.accept(SLEIGH_ITEM.get());
                out.accept(SANTA_HAT.get());
                out.accept(PRESENT_ITEM.get());
                out.accept(CHRISTMAS_LEAVES_ITEM.get());
                out.accept(CHRISTMAS_STAR_ITEM.get());
                out.accept(FIREPLACE_ITEM.get());
                out.accept(REINDEER_SPAWN_EGG.get());
                out.accept(GINGERBREAD_MAN_SPAWN_EGG.get());
                out.accept(RUDOLPH_SPAWN_EGG.get());
                out.accept(RUDOLPH_SKULL_ITEM.get());
            }).build());

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        PARTICLES.register(bus);
        BLOCK_ENTITIES.register(bus);
        COMPONENTS.register(bus);
        ARMOR.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EFFECTS.register(bus);
        SOUNDS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener(ChristmasRegistry::attributes);
        bus.addListener(ChristmasRegistry::spawnRules);
    }

    private static void attributes(EntityAttributeCreationEvent e) {
        e.put(REINDEER.get(), ReindeerEntity.createAttributes().build());
        e.put(KRAMPUS.get(), com.bino.binoschristmas.krampus.KrampusEntity.createAttributes().build());
        e.put(GINGERBREAD_MAN.get(), com.bino.binoschristmas.cookie.GingerbreadManEntity.createAttributes().build());
    }

    private static void spawnRules(RegisterSpawnPlacementsEvent e) {
        e.register(REINDEER.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ReindeerEntity::checkSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
