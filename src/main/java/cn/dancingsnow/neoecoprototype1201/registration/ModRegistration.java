package cn.dancingsnow.neoecoprototype1201.registration;

import cn.dancingsnow.neoecoae.blocks.ECOMachineCasing;
import cn.dancingsnow.neoecoae.blocks.ECOMachineInterface;
import cn.dancingsnow.neoecoae.blocks.storage.ECODriveBlock;
import cn.dancingsnow.neoecoae.blocks.storage.ECOEnergyCellBlock;
import cn.dancingsnow.neoecoae.blocks.storage.ECOStorageVentBlock;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingParallelCore;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingPatternBus;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingVent;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingWorker;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOFluidInputHatchBlock;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOFluidOutputHatchBlock;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.api.SimplifyCraftingTier;
import cn.dancingsnow.neoecoprototype1201.api.SimplifyTier;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationCoolingControllerBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationDriveBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationInterfaceBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationNetworkInterfaceBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationParallelCoreBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationSystemBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationTransmitterBlock;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyEnergizedComputationCoreBlock;
import cn.dancingsnow.neoecoprototype1201.block.crafting.SimplifyCraftingInterfaceBlock;
import cn.dancingsnow.neoecoprototype1201.block.crafting.SimplifyCraftingNetworkInterfaceBlock;
import cn.dancingsnow.neoecoprototype1201.block.crafting.DollCraftingUnitBlock;
import cn.dancingsnow.neoecoprototype1201.block.crafting.DollCraftingUnitType;
import cn.dancingsnow.neoecoprototype1201.block.crafting.SimplifyCraftingSystemBlock;
import cn.dancingsnow.neoecoprototype1201.block.crafting.SimplifyPatternProviderBlock;
import cn.dancingsnow.neoecoprototype1201.block.decoration.GiantDollBlock;
import cn.dancingsnow.neoecoprototype1201.block.decoration.NamedDollBlock;
import cn.dancingsnow.neoecoprototype1201.block.storage.EnergizedMEChestBlock;
import cn.dancingsnow.neoecoprototype1201.block.storage.SimplifyStorageControllerBlock;
import cn.dancingsnow.neoecoprototype1201.block.storage.SimplifyStorageInterfaceBlock;
import cn.dancingsnow.neoecoprototype1201.items.FumoItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Blocks and block items of the L1 storage matrix.
 *
 * <p>Named {@code ModRegistration} on purpose: the 1.21.1 line keeps its registrations in a class of
 * the same name, so a structure file copied between the two lines resolves its imports unchanged.
 * Block entity types live in {@link ModBlockEntities}: AE2's block base reads the type out of the
 * block properties, and a block registered without one keeps a null type and crashes as soon as a
 * placed block is used.
 */
public final class ModRegistration {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, Prototype1201.MOD_ID);
    public static final DeferredRegister<Item> BLOCK_ITEMS =
            DeferredRegister.create(Registries.ITEM, Prototype1201.MOD_ID);

    /** DeferredRegister is not iterable, so the creative tab reads this instead. */
    public static final List<RegistryObject<Item>> TAB_BLOCK_ITEMS = new ArrayList<>();

    /**
     * Mirrors eco's own blocks, which copy iron's properties instead of naming a material. The block
     * entity type is not part of the properties here: 1.20.1 has no Properties#blockEntity, so
     * ModBlockEntities back-fills it through AEBaseEntityBlock#setBlockEntity.
     */
    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK);
    }

    private static RegistryObject<Block> registerBlock(String name, Supplier<Block> block) {
        return registerBlock(name, block, true);
    }

    private static RegistryObject<Block> registerBlock(String name, Supplier<Block> block, boolean inCreativeTab) {
        RegistryObject<Block> registered = BLOCKS.register(name, block);
        RegistryObject<Item> item = BLOCK_ITEMS.register(name,
                () -> new BlockItem(registered.get(), new Item.Properties()));
        if (inCreativeTab) {
            TAB_BLOCK_ITEMS.add(item);
        }
        return registered;
    }

    /**
     * Same as {@link #registerBlock}, but the item is AE2's {@code EnergyCellBlockItem}: a battery that
     * carries its charge has to show it in the tooltip and let a charger read it, and both hang off
     * {@code IAEItemPowerStorage}, which a plain BlockItem does not implement.
     */
    private static RegistryObject<Block> registerCell(String name, Supplier<Block> block) {
        RegistryObject<Block> registered = BLOCKS.register(name, block);
        RegistryObject<Item> item = BLOCK_ITEMS.register(name,
                () -> new appeng.block.networking.EnergyCellBlockItem(registered.get(), new Item.Properties()));
        TAB_BLOCK_ITEMS.add(item);
        return registered;
    }

    public static final RegistryObject<Block> SIMPLIFY_STORAGE_CONTROLLER_BLOCK =
            registerBlock("simplify_storage_controller",
                    () -> new SimplifyStorageControllerBlock(
                            metal().noOcclusion()));
    public static final RegistryObject<Block> SIMPLIFY_STORAGE_CASING_BLOCK =
            registerBlock("simplify_storage_casing",
                    () -> new ECOMachineCasing<NEStorageCluster>(metal()));
    public static final RegistryObject<Block> SIMPLIFY_DRIVE_BLOCK =
            registerBlock("simplify_drive",
                    () -> new ECODriveBlock(metal().noOcclusion()));
    /**
     * The two interface blocks are deliberately different classes: the plain one opens nothing, the
     * communication one keeps eco's interface UI. They also get separate block entity types (see
     * ModBlockEntities) so AE2's network tool can name each by its own item.
     */
    public static final RegistryObject<Block> SIMPLIFY_STORAGE_INTERFACE_BLOCK =
            registerBlock("simplify_storage_interface",
                    () -> new SimplifyStorageInterfaceBlock(metal()));
    public static final RegistryObject<Block> SIMPLIFY_STORAGE_NETWORK_INTERFACE_BLOCK =
            registerBlock("simplify_storage_network_interface",
                    () -> new ECOMachineInterface<NEStorageCluster>(metal()));
    public static final RegistryObject<Block> SIMPLIFY_STORAGE_VENT_BLOCK =
            registerBlock("simplify_storage_vent",
                    () -> new ECOStorageVentBlock(
                            metal()));
    public static final RegistryObject<Block> SIMPLIFY_ENERGY_CELL_BLOCK =
            registerBlock("simplify_energy_cell",
                    () -> new ECOEnergyCellBlock(
                            metal().noOcclusion()));

    /**
     * Guide-only block with no BlockItem and no recipe: its blockstate draws the large integrated working
     * station's working model for the processor-assembly card's guide scene. GuideMe hands the baked model
     * {@code ModelData.EMPTY} and its level has no block entities, so eco's {@code WorkstationModuleBakedModel}
     * cannot look up a module id there - a plain blockstate is the way around that.
     */
    public static final RegistryObject<Block> WORKSTATION_PREVIEW_BLOCK =
            BLOCKS.register("workstation_preview",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.WorkstationPreviewBlock(
                            BlockBehaviour.Properties.of()
                                    .mapColor(net.minecraft.world.level.material.MapColor.METAL)
                                    .strength(1.0F).noOcclusion()));

    /**
     * Single-cell ME chests. The EC1 tier accepts AE2 and eco cells up to tier 0; the energized tier
     * additionally accepts eco cells up to tier 2 and the infinite item cell, and holds a 20M AE buffer.
     * Both share one block entity and one menu; the block id chooses the buffer and the cell filter.
     */
    public static final RegistryObject<Block> EC1_ME_CHEST_BLOCK =
            registerBlock("ec1_me_chest", EnergizedMEChestBlock::new);
    public static final RegistryObject<Block> ENERGIZED_ME_CHEST_BLOCK =
            registerBlock("energized_me_chest", EnergizedMEChestBlock::new);

    /**
     * The block at the heart of every floating comet. Unbreakable in practice (200s break time, 2400
     * blast resistance, diamond-tier gate in #minecraft:needs_diamond_tool) and self-lit, because a
     * player is meant to find it as the landmark inside the End rock rather than mine it casually.
     */
    public static final RegistryObject<Block> METEORITE_CORE =
            registerBlock("meteorite_core", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.STONE)
                    .strength(200.0F, 2400.0F).requiresCorrectToolForDrops()
                    .lightLevel(state -> 6)));
    public static final RegistryObject<Block> METEORITE_DISSOCIATOR_BLOCK =
            registerBlock("meteorite_dissociator", () -> new cn.dancingsnow.neoecoprototype1201.block.dissociation
                    .MeteoriteDissociatorBlock(metal().noOcclusion().requiresCorrectToolForDrops()));

    // ============================ standalone AE2-side devices ============================

    /**
     * The two interface machines are AE2's own {@code InterfaceBlock} with no subclass: nothing on the block
     * side is ours. AE2's no-arg constructor copies its own metal properties, so {@link #metal()} is not
     * applied here - passing our properties would need a constructor AE2 does not have.
     */
    public static final RegistryObject<Block> SIMPLIFY_POWERED_ME_INTERFACE_BLOCK =
            registerBlock("simplify_powered_me_interface", appeng.block.misc.InterfaceBlock::new);
    public static final RegistryObject<Block> SUPERCONDUCTIVE_INTERFACE_BLOCK =
            registerBlock("superconductive_interface", appeng.block.misc.InterfaceBlock::new);

    /** AE, not FE. The second id says 512g on both lines while its buffer is 256G - the guide page says so. */
    private static final double ENERGIZED_CELL_CAPACITY_16G = 16_000_000_000.0;
    private static final double ENERGIZED_CELL_CAPACITY_256G = 256_000_000_000.0;

    /**
     * The two standalone batteries. AE2's own {@code EnergyCellBlock} is the base because on this engine it
     * already carries the whole contract: it publishes an {@code IAEPowerStorage} node, persists its charge,
     * hands that charge to the dropped item, shows it in the tooltip, and takes the buffer size in its
     * constructor. Charge rate follows AE2's dense cell (one thousandth of the buffer per tick); the two
     * priorities are ours, set above AE2's dense 1600 so the bigger battery is filled first.
     * The price of reusing it is the one the two interfaces above already pay: that constructor chooses its
     * own properties ({@code glassProps()}), so {@link #metal()} cannot be applied from here.
     */
    public static final RegistryObject<Block> ENERGIZED_ENERGY_CELL_16G_BLOCK =
            registerCell("energized_energy_cell_16g",
                    () -> new appeng.block.networking.EnergyCellBlock(
                            ENERGIZED_CELL_CAPACITY_16G, ENERGIZED_CELL_CAPACITY_16G / 1000.0, 3200));
    public static final RegistryObject<Block> ENERGIZED_ENERGY_CELL_512G_BLOCK =
            registerCell("energized_energy_cell_512g",
                    () -> new appeng.block.networking.EnergyCellBlock(
                            ENERGIZED_CELL_CAPACITY_256G, ENERGIZED_CELL_CAPACITY_256G / 1000.0, 6400));

    /**
     * Standalone 100,000 AE battery, the L1 counterpart of the energized cells above and the direct
     * ingredient of the 200,000 AE subsystem energy cell. Reuses AE2's own EnergyCellBlock/BE, so the
     * charge and its transfer to the dropped item work with no custom block entity. Priority 800 sits
     * below AE2's dense cell (1600) and ours (3200/6400), so larger batteries fill first.
     */
    private static final double L1_ENERGY_CELL_CAPACITY = 100_000.0;

    public static final RegistryObject<Block> L1_ENERGY_CELL_BLOCK =
            registerCell("l1_energy_cell",
                    () -> new appeng.block.networking.EnergyCellBlock(
                            L1_ENERGY_CELL_CAPACITY, L1_ENERGY_CELL_CAPACITY / 1000.0, 800));
    /**
     * The assembler is our own subclass of AE2's, unlike the two interfaces above: it carries a block
     * identity of its own because the machine has to name itself to terminals (see
     * {@code SimplifyStonecuttingAssemblerBlockEntity#getCraftingMachineInfo}).
     */
    public static final RegistryObject<Block> SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK =
            registerBlock("simplify_stonecutting_assembler",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.crafting
                            // noOcclusion, not plain metal(): this model is 13 elements with 32 cullfaces, so
                            // every face that touches a full block is skipped unless the block says it does
                            // not occlude. Same rule the computation and crafting helpers already follow.
                            .SimplifyStonecuttingAssemblerBlock(metal().noOcclusion()));

    /** The family's volume half: declared and inscriber-derived recipes alike, on its own block. */
    public static final RegistryObject<Block> EC9_PROCESSOR_ASSEMBLER_BLOCK =
            registerBlock("ec9_processor_assembler",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.crafting
                            .SimplifyStonecuttingAssemblerBlock(metal().noOcclusion()));

    /**
     * The pigmee-flavoured machine from the 1.21.1 crossover family: same block class, {@code Family.PIGMEE}.
     * Always registered (its class never references pigmeecraft), while the creative tab, JEI/EMI and the
     * screen style gate on {@code Registration#pigmeeCompatLoaded()}.
     */
    public static final RegistryObject<Block> PIGMEE_ASSEMBLER_BLOCK =
            BLOCKS.register("pigmee_processor_assembler",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.crafting
                            .SimplifyStonecuttingAssemblerBlock(metal().noOcclusion()));
    public static final RegistryObject<Item> PIGMEE_ASSEMBLER_ITEM =
            BLOCK_ITEMS.register("pigmee_processor_assembler",
                    () -> new BlockItem(PIGMEE_ASSEMBLER_BLOCK.get(), new Item.Properties()));

    /**
     * The L1 shell material, and the thing the assembler is built from. Plain block on purpose: eco's own
     * {@code ECOMachineCasing} is a multiblock member, and a crafting material that can complete a machine
     * would be a trap. Properties follow this line's other casings rather than the 1.21.1 numbers.
     */
    public static final RegistryObject<Block> SIMPLIFY_GREEN_ALUMINUM_CASING_BLOCK =
            registerBlock("simplify_green_aluminum_casing",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.SimplifyCasingBlock(metal().noOcclusion()));

    // ============================ Grette crystal family ============================

    private static BlockBehaviour.Properties gretteBudProperties() {
        return BlockBehaviour.Properties.copy(Blocks.SMALL_AMETHYST_BUD)
                .mapColor(net.minecraft.world.level.material.MapColor.DIAMOND)
                .noOcclusion().strength(0.5F)
                .sound(net.minecraft.world.level.block.SoundType.SMALL_AMETHYST_BUD)
                .requiresCorrectToolForDrops()
                .lightLevel(state -> state.getValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING)
                        .getAxis() == net.minecraft.core.Direction.Axis.Y ? 4 : 2);
    }

    // Buds / clusters stay out of the creative tab; 1.20.1 takes integer dimensions, so the source's
    // 3.5 small-bud inset uses vanilla's 3 here. GRETTE_CRYSTAL_BLOCK joins the 24-block building tab.
    public static final RegistryObject<Block> SMALL_GRETTE_BUD =
            registerBlock("small_grette_bud",
                    () -> new net.minecraft.world.level.block.AmethystClusterBlock(3, 3, gretteBudProperties()), false);
    public static final RegistryObject<Block> MEDIUM_GRETTE_BUD =
            registerBlock("medium_grette_bud",
                    () -> new net.minecraft.world.level.block.AmethystClusterBlock(4, 3, gretteBudProperties()), false);
    public static final RegistryObject<Block> LARGE_GRETTE_BUD =
            registerBlock("large_grette_bud",
                    () -> new net.minecraft.world.level.block.AmethystClusterBlock(5, 2, gretteBudProperties()), false);
    public static final RegistryObject<Block> GRETTE_CLUSTER =
            registerBlock("grette_cluster",
                    () -> new net.minecraft.world.level.block.AmethystClusterBlock(7, 1, gretteBudProperties()), false);
    public static final RegistryObject<Block> GRETTE_CRYSTAL_BLOCK =
            registerBlock("grette_crystal_block", () -> new Block(BlockBehaviour.Properties.copy(Blocks.AMETHYST_BLOCK)
                    .mapColor(net.minecraft.world.level.material.MapColor.DIAMOND).strength(1.5F).noOcclusion()
                    .sound(net.minecraft.world.level.block.SoundType.AMETHYST)
                    .requiresCorrectToolForDrops().lightLevel(state -> 4)));

    // Grette-palette counterpart of AE2's quartz building chain: six main blocks, each with a slab,
    // stairs and wall. Models and blockstates mirror AE2's vanilla geometry, so no Athena CTM or AE2
    // quartz textures are needed. Temporary art-review toggle, mirroring the 1.21.1 line: keep only
    // the plain crystal block family registered while the other five decorative variants are staged
    // out of the creative tab, tags and recipe list. Their lang, models, textures and loot tables stay
    // on disk, so flipping this to true and restoring their recipes brings the full chain back.
    public static final boolean GRETTE_FULL_BUILDING_FAMILY = false;
    private static BlockBehaviour.Properties gretteBuildingProperties() {
        return BlockBehaviour.Properties.copy(Blocks.AMETHYST_BLOCK)
                .mapColor(net.minecraft.world.level.material.MapColor.DIAMOND)
                .strength(1.5F)
                .sound(net.minecraft.world.level.block.SoundType.AMETHYST)
                .requiresCorrectToolForDrops()
                .lightLevel(state -> 4);
    }

    public static final RegistryObject<Block> GRETTE_CRYSTAL_SLAB =
            registerBlock("grette_crystal_slab",
                    () -> new net.minecraft.world.level.block.SlabBlock(gretteBuildingProperties()));
    public static final RegistryObject<Block> GRETTE_CRYSTAL_STAIRS =
            registerBlock("grette_crystal_stairs", () -> new net.minecraft.world.level.block.StairBlock(
                    GRETTE_CRYSTAL_BLOCK.get().defaultBlockState(), gretteBuildingProperties()));
    public static final RegistryObject<Block> GRETTE_CRYSTAL_WALL =
            registerBlock("grette_crystal_wall", () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                    .GretteWallBlock(gretteBuildingProperties()));

    public static final RegistryObject<Block> GRETTE_CUT_CRYSTAL_BLOCK =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_cut_crystal_block",
                    () -> new Block(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CUT_CRYSTAL_SLAB =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_cut_crystal_slab",
                    () -> new net.minecraft.world.level.block.SlabBlock(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CUT_CRYSTAL_STAIRS =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_cut_crystal_stairs",
                    () -> new net.minecraft.world.level.block.StairBlock(
                            GRETTE_CUT_CRYSTAL_BLOCK.get().defaultBlockState(), gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CUT_CRYSTAL_WALL =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_cut_crystal_wall",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                            .GretteWallBlock(gretteBuildingProperties())) : null;

    public static final RegistryObject<Block> GRETTE_PILLAR =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_pillar",
                    () -> new net.minecraft.world.level.block.RotatedPillarBlock(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_PILLAR_SLAB =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_pillar_slab",
                    () -> new net.minecraft.world.level.block.SlabBlock(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_PILLAR_STAIRS =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_pillar_stairs",
                    () -> new net.minecraft.world.level.block.StairBlock(
                            GRETTE_PILLAR.get().defaultBlockState(), gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_PILLAR_WALL =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_pillar_wall",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                            .GretteWallBlock(gretteBuildingProperties())) : null;

    public static final RegistryObject<Block> GRETTE_CRYSTAL_BRICKS =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_crystal_bricks",
                    () -> new Block(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CRYSTAL_BRICK_SLAB =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_crystal_brick_slab",
                    () -> new net.minecraft.world.level.block.SlabBlock(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CRYSTAL_BRICK_STAIRS =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_crystal_brick_stairs",
                    () -> new net.minecraft.world.level.block.StairBlock(
                            GRETTE_CRYSTAL_BRICKS.get().defaultBlockState(), gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CRYSTAL_BRICK_WALL =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_crystal_brick_wall",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                            .GretteWallBlock(gretteBuildingProperties())) : null;

    public static final RegistryObject<Block> GRETTE_CHISELED_CRYSTAL_BLOCK =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_chiseled_crystal_block",
                    () -> new Block(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CHISELED_CRYSTAL_SLAB =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_chiseled_crystal_slab",
                    () -> new net.minecraft.world.level.block.SlabBlock(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CHISELED_CRYSTAL_STAIRS =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_chiseled_crystal_stairs",
                    () -> new net.minecraft.world.level.block.StairBlock(
                            GRETTE_CHISELED_CRYSTAL_BLOCK.get().defaultBlockState(),
                            gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_CHISELED_CRYSTAL_WALL =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_chiseled_crystal_wall",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                            .GretteWallBlock(gretteBuildingProperties())) : null;

    public static final RegistryObject<Block> GRETTE_SMOOTH_CRYSTAL_BLOCK =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_smooth_crystal_block",
                    () -> new Block(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_SMOOTH_CRYSTAL_SLAB =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_smooth_crystal_slab",
                    () -> new net.minecraft.world.level.block.SlabBlock(gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_SMOOTH_CRYSTAL_STAIRS =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_smooth_crystal_stairs",
                    () -> new net.minecraft.world.level.block.StairBlock(
                            GRETTE_SMOOTH_CRYSTAL_BLOCK.get().defaultBlockState(), gretteBuildingProperties())) : null;
    public static final RegistryObject<Block> GRETTE_SMOOTH_CRYSTAL_WALL =
            GRETTE_FULL_BUILDING_FAMILY ? registerBlock("grette_smooth_crystal_wall",
                    () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                            .GretteWallBlock(gretteBuildingProperties())) : null;

    // Worst first so each lazy decay supplier names an already declared registration.
    public static final RegistryObject<Block> DAMAGED_BUDDING_GRETTE =
            registerBlock("damaged_budding_grette", () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                    .GretteBuddingBlock(() -> GRETTE_CRYSTAL_BLOCK.get(), gretteGrowth()), false);
    public static final RegistryObject<Block> CHIPPED_BUDDING_GRETTE =
            registerBlock("chipped_budding_grette", () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                    .GretteBuddingBlock(() -> DAMAGED_BUDDING_GRETTE.get(), gretteGrowth()), false);
    public static final RegistryObject<Block> FLAWED_BUDDING_GRETTE =
            registerBlock("flawed_budding_grette", () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                    .GretteBuddingBlock(() -> CHIPPED_BUDDING_GRETTE.get(), gretteGrowth()), false);
    public static final RegistryObject<Block> FLAWLESS_BUDDING_GRETTE =
            registerBlock("flawless_budding_grette", () -> new cn.dancingsnow.neoecoprototype1201.block.grette
                    .GretteBuddingBlock(gretteGrowth()), false);

    private static cn.dancingsnow.neoecoprototype1201.block.grette.GretteBuddingBlock.GretteGrowth gretteGrowth() {
        return new cn.dancingsnow.neoecoprototype1201.block.grette.GretteBuddingBlock.GretteGrowth(
                SMALL_GRETTE_BUD.get(), MEDIUM_GRETTE_BUD.get(), LARGE_GRETTE_BUD.get(), GRETTE_CLUSTER.get(),
                net.minecraft.world.level.block.AmethystClusterBlock.FACING,
                net.minecraft.world.level.block.AmethystClusterBlock.WATERLOGGED);
    }

    // ============================ L1 computation blocks ============================

    /**
     * The whole computation family copies iron's properties and adds noOcclusion, same as the 1.21.1
     * line: the models are shells with open faces rather than full cubes.
     */
    private static BlockBehaviour.Properties computation() {
        return metal().noOcclusion();
    }

    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_SYSTEM_BLOCK =
            registerBlock("simplify_computation_system",
                    () -> new SimplifyComputationSystemBlock(computation()));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_DRIVE_BLOCK =
            registerBlock("simplify_computation_drive",
                    () -> new SimplifyComputationDriveBlock(computation()));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_THREADING_CORE_BLOCK =
            registerBlock("simplify_computation_threading_core",
                    () -> new SimplifyComputationThreadingCoreBlock(computation()));
    public static final RegistryObject<Block> ENERGIZED_COMPUTATION_THREADING_CORE_BLOCK =
            registerBlock("energized_computation_threading_core",
                    () -> new SimplifyComputationThreadingCoreBlock(computation(),
                            SimplifyTier.L1_ENERGIZED_THREADING));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_PARALLEL_CORE_BLOCK =
            registerBlock("simplify_computation_parallel_core",
                    () -> new SimplifyComputationParallelCoreBlock(computation()));
    public static final RegistryObject<Block> ENERGIZED_COMPUTATION_CORE_BLOCK =
            registerBlock("energized_computation_core",
                    () -> new SimplifyEnergizedComputationCoreBlock(computation(),
                            SimplifyTier.L1_PARALLEL_SWITCH));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_COOLING_CONTROLLER_BLOCK =
            registerBlock("simplify_computation_cooling_controller",
                    () -> new SimplifyComputationCoolingControllerBlock(computation()));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_TRANSMITTER_BLOCK =
            registerBlock("simplify_computation_transmitter",
                    () -> new SimplifyComputationTransmitterBlock(computation()));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_INTERFACE_BLOCK =
            registerBlock("simplify_computation_interface",
                    () -> new SimplifyComputationInterfaceBlock(computation()));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_NETWORK_INTERFACE_BLOCK =
            registerBlock("simplify_computation_network_interface",
                    () -> new SimplifyComputationNetworkInterfaceBlock(computation()));
    public static final RegistryObject<Block> SIMPLIFY_COMPUTATION_CASING_BLOCK =
            registerBlock("simplify_computation_casing",
                    () -> new ECOMachineCasing<NEComputationCluster>(metal()));

    // ============================ L1 crafting blocks ============================

    /** The same shell rule as the computation family: these models are open frames, not full cubes. */
    private static BlockBehaviour.Properties crafting() {
        return metal().noOcclusion();
    }

    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_SYSTEM_BLOCK =
            registerBlock("simplify_crafting_system",
                    () -> new SimplifyCraftingSystemBlock(crafting()));
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_PATTERN_BUS_BLOCK =
            registerBlock("simplify_crafting_pattern_bus",
                    () -> new ECOCraftingPatternBus(crafting()));
    /**
     * The L1 pattern provider. Not a cluster member and not eco's machine: AE2's own provider block, whose
     * only opening is that its properties are AE2's {@code metalProps()} - this generation's constructor
     * takes nothing at all, so there is no noOcclusion to ask for and the box is a full cube by design.
     */
    public static final RegistryObject<Block> SIMPLIFY_PATTERN_PROVIDER_BLOCK =
            registerBlock("simplify_pattern_provider", SimplifyPatternProviderBlock::new);
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_WORKER_BLOCK =
            registerBlock("simplify_crafting_worker",
                    () -> new ECOCraftingWorker(crafting()));
    /** eco's own block class, because the only thing a subclass could add here is the tier it already takes. */
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_PARALLEL_CORE_BLOCK =
            registerBlock("simplify_crafting_parallel_core",
                    () -> new ECOCraftingParallelCore(crafting(), SimplifyCraftingTier.L1));
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_VENT_BLOCK =
            registerBlock("simplify_crafting_vent",
                    () -> new ECOCraftingVent(crafting()));
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_INTERFACE_BLOCK =
            registerBlock("simplify_crafting_interface",
                    () -> new SimplifyCraftingInterfaceBlock(crafting()));
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_NETWORK_INTERFACE_BLOCK =
            registerBlock("simplify_crafting_network_interface",
                    () -> new SimplifyCraftingNetworkInterfaceBlock(crafting()));
    public static final RegistryObject<Block> SIMPLIFY_CRAFTING_CASING_BLOCK =
            registerBlock("simplify_crafting_casing",
                    () -> new ECOMachineCasing<NECraftingCluster>(metal()));
    public static final RegistryObject<Block> SIMPLIFY_FLUID_INPUT_HATCH_BLOCK =
            registerBlock("simplify_fluid_input_hatch",
                    () -> new ECOFluidInputHatchBlock(crafting()));
    public static final RegistryObject<Block> SIMPLIFY_FLUID_OUTPUT_HATCH_BLOCK =
            registerBlock("simplify_fluid_output_hatch",
                    () -> new ECOFluidOutputHatchBlock(crafting()));

    // ==================== ECOP crafting units (AE2 CPU members) ====================

    /**
     * An L1 plain crafting unit and its 4M storage upgrade: both are {@link appeng.block.crafting.AbstractCraftingUnitBlock}
     * over AE2's {@link appeng.blockentity.crafting.CraftingBlockEntity}, so AE2's CPU calculator accepts them
     * as members and sums their bytes and threads. Each contributes 16 threads (AE2's per-block hard limit),
     * and the storage adds {@code 1L << 22} bytes; one of each forms a 32 co-processor CPU. The type is
     * registered before the item and resolves it late through a supplier, exactly as on the plushie CPU.
     */
    public static final RegistryObject<Block> CRAFTING_UNIT_BLOCK =
            BLOCKS.register("simplify_crafting_unit", ModRegistration::newCraftingUnit);
    public static final RegistryObject<Item> CRAFTING_UNIT_ITEM =
            BLOCK_ITEMS.register("simplify_crafting_unit",
                    () -> new BlockItem(CRAFTING_UNIT_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<Block> CRAFTING_STORAGE_4M_BLOCK =
            BLOCKS.register("simplify_crafting_storage_4m", ModRegistration::newCraftingStorage4M);
    public static final RegistryObject<Item> CRAFTING_STORAGE_4M_ITEM =
            BLOCK_ITEMS.register("simplify_crafting_storage_4m",
                    () -> new BlockItem(CRAFTING_STORAGE_4M_BLOCK.get(), new Item.Properties()));
    static {
        TAB_BLOCK_ITEMS.add(CRAFTING_UNIT_ITEM);
        TAB_BLOCK_ITEMS.add(CRAFTING_STORAGE_4M_ITEM);
    }

    private static cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingUnitBlock newCraftingUnit() {
        return new cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingUnitBlock(metal(),
                new cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingUnitType(
                        () -> CRAFTING_UNIT_ITEM.get()));
    }

    private static cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingStorage4MBlock newCraftingStorage4M() {
        return new cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingStorage4MBlock(metal(),
                new cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingStorage4MType(
                        () -> CRAFTING_STORAGE_4M_ITEM.get()));
    }

    /** The dolls' family colour, taken from the same green her lamp strip uses. */
    private static final int NAME_THEME_GREEN = 0xFF94EDAB;

    /**
     * The CPU plushie's own name colour. Deliberately not one of the tier numbers: those mean "starts at
     * this rung" on the migration ladder, and a plushie CPU is not a tier rung - the letters are the pack's
     * blue, reused because the shelf needs the working doll to read apart from the plain one.
     */
    private static final int NAME_THEME_CPU_DOLL = 0xFF80AEFF;

    /**
     * What the dolls are made of. Their face is in their texture, so nothing resolves a skin - only the
     * shared {@link cn.dancingsnow.neoecoprototype1201.blockentity.decoration.NamedDollBlockEntity}, which
     * exists to sweep for creepers, and one client renderer for the giant plushie.
     *
     * <p>The light level is a design choice carried over from the 1.21.1 line, not a fact this file can
     * justify: the plushie was given one on purpose and the other dolls inherited it.</p>
     */
    private static BlockBehaviour.Properties dollProperties() {
        return BlockBehaviour.Properties.of().strength(0.8F)
                .sound(net.minecraft.world.level.block.SoundType.WOOL).noOcclusion()
                .lightLevel(state -> 15);
    }

    /** A doll's worn stats: its own armour, then whatever effects it hands out on top of the night vision. */
    private static FumoItem.DollStats dollStats(float armor, float toughness,
                                                FumoItem.DollEffect... extra) {
        return new FumoItem.DollStats(armor, toughness, java.util.List.of(extra), 0.0D);
    }

    /** The same for the doll that also feeds what its wearer is carrying; the rate is its own constant. */
    private static FumoItem.DollStats chargingDollStats(float armor, float toughness,
                                                        FumoItem.DollEffect... extra) {
        return new FumoItem.DollStats(armor, toughness, java.util.List.of(extra), 100.0D);
    }

    /** One effect at one level - amplifier 0 is the first level, as everywhere else in vanilla. */
    private static FumoItem.DollEffect dollEffect(net.minecraft.world.effect.MobEffect effect, int amplifier) {
        return new FumoItem.DollEffect(effect, amplifier);
    }

    /**
     * A doll's wearable item, registered against the block named above it. The plain {@link #registerBlock}
     * would hand back a {@code BlockItem}, and these need the {@link FumoItem} that carries the armour, the
     * effects and the worn tooltip - which is also why the tab entry is added here rather than there.
     */
    private static RegistryObject<Item> registerDollItem(String name, RegistryObject<? extends Block> block,
                                                         FumoItem.DollStats stats,
                                                         @Nullable Integer nameColor, boolean shiny) {
        java.util.function.Supplier<Item> factory = () -> new FumoItem(block.get(),
                new Item.Properties().stacksTo(16), stats, nameColor, shiny);
        RegistryObject<Item> item = BLOCK_ITEMS.register(name, factory);
        TAB_BLOCK_ITEMS.add(item);
        return item;
    }

    public static final RegistryObject<NamedDollBlock> FUMO_DOLL_RELIQWQ_BLOCK =
            BLOCKS.register("fumo_doll_reliqwq", () -> new NamedDollBlock(dollProperties()));
    public static final RegistryObject<Item> FUMO_DOLL_RELIQWQ_ITEM =
            registerDollItem("fumo_doll_reliqwq", FUMO_DOLL_RELIQWQ_BLOCK,
                    dollStats(4.0F, 2.0F), NAME_THEME_GREEN, false);

    public static final RegistryObject<NamedDollBlock> FUMO_DOLL_YANG120_BLOCK =
            BLOCKS.register("fumo_doll_yang120", () -> new NamedDollBlock(dollProperties()));
    public static final RegistryObject<Item> FUMO_DOLL_YANG120_ITEM =
            registerDollItem("fumo_doll_yang120", FUMO_DOLL_YANG120_BLOCK,
                    dollStats(4.0F, 2.0F), NAME_THEME_GREEN, false);

    /**
     * The same plushie with a crafting CPU inside it. It is a second block rather than the shipped doll
     * turned into one, because {@code fumo_doll_yang120} has been in every jar since this line's 1.0.0: a
     * world that already has one set down loads its saved {@code NamedDollBlockEntity} against a
     * crafting-unit block, and vanilla refuses that. The 1.21.1 line read that failure once per chunk load
     * as {@code IllegalStateException: Invalid block entity ... got DollCraftingUnitBlock[fumo_doll_yang120]}
     * thrown out of {@code BlockEntity.create}, which leaves that cell with no block entity of any kind.
     */
    public static final RegistryObject<DollCraftingUnitBlock> FUMO_DOLL_YANG120_CPU_BLOCK =
            BLOCKS.register("fumo_doll_yang120_cpu", ModRegistration::newYang120CpuDoll);
    public static final RegistryObject<Item> FUMO_DOLL_YANG120_CPU_ITEM =
            registerDollItem("fumo_doll_yang120_cpu", FUMO_DOLL_YANG120_CPU_BLOCK,
                    dollStats(4.0F, 2.0F), NAME_THEME_CPU_DOLL, false);

    /**
     * Built in a method rather than in the field's own initializer, because the unit names the doll's item
     * and the item names this block: the unit resolves the item when AE2 asks it, which is after both are
     * registered, but a forward reference in an initializer is illegal to the compiler either way.
     *
     * <p>The two numbers are copied from the 1.21.1 line rather than re-derived: twelve of this project's
     * 1M byte cells and the twelve threads that go with them. They are not read from {@code SimplifyTier},
     * because a plushie is not a tier rung - and not read from the server config, because the CPU's size is
     * baked into the block at registration time and AE2 asks it during cluster formation, where a config
     * change would silently re-form every plushie in the world at a different size.</p>
     */
    private static DollCraftingUnitBlock newYang120CpuDoll() {
        return new DollCraftingUnitBlock(dollProperties(), new DollCraftingUnitType(
                // The same byte arithmetic as SimplifyFeStorageCellItem.BYTES_1M, twelve of them.
                12L << 20, 12, () -> FUMO_DOLL_YANG120_CPU_ITEM.get(), "yang咪口算单元"));
    }

    public static final RegistryObject<NamedDollBlock> FUMO_DOLL_KOOOKI_BLOCK =
            BLOCKS.register("fumo_doll_kouooki", () -> new NamedDollBlock(dollProperties()));
    public static final RegistryObject<Item> FUMO_DOLL_KOOOKI_ITEM =
            registerDollItem("fumo_doll_kouooki", FUMO_DOLL_KOOOKI_BLOCK,
                    dollStats(1.0F, 5.0F), NAME_THEME_GREEN, false);

    public static final RegistryObject<NamedDollBlock> FUMO_DOLL_TEDXENON_BLOCK =
            BLOCKS.register("fumo_doll_tedxenon", () -> new NamedDollBlock(dollProperties()));
    public static final RegistryObject<Item> FUMO_DOLL_TEDXENON_ITEM =
            registerDollItem("fumo_doll_tedxenon", FUMO_DOLL_TEDXENON_BLOCK,
                    chargingDollStats(6.0F, 1.0F,
                            dollEffect(net.minecraft.world.effect.MobEffects.REGENERATION, 1),
                            dollEffect(net.minecraft.world.effect.MobEffects.LUCK, 0)),
                    NAME_THEME_GREEN, false);

    /**
     * The plushie drawn three times her size, standing on the one block she was set down on. She is
     * decoration only - no CPU, no grid node - and she carries no model of her own: the block declares
     * itself {@link net.minecraft.world.level.block.RenderShape#INVISIBLE} and
     * {@link cn.dancingsnow.neoecoprototype1201.client.renderer.blockentity.GiantPlushieRenderer} draws the
     * plain doll's model scaled up, which is why the blockstate still names her model (breaking particles
     * and the fallback path read it).
     */
    public static final RegistryObject<GiantDollBlock> FUMO_DOLL_YANG120_GIANT_BLOCK =
            BLOCKS.register("fumo_doll_yang120_giant", () -> new GiantDollBlock(dollProperties()));
    public static final RegistryObject<Item> FUMO_DOLL_YANG120_GIANT_ITEM =
            registerDollItem("fumo_doll_yang120_giant", FUMO_DOLL_YANG120_GIANT_BLOCK,
                    dollStats(4.0F, 2.0F), null, true);

    private ModRegistration() {
    }
}
