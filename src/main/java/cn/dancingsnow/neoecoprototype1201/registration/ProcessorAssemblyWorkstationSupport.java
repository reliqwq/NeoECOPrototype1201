package cn.dancingsnow.neoecoprototype1201.registration;

import cn.dancingsnow.neoecoae.api.workstation.ECOWorkstationModules;
import cn.dancingsnow.neoecoae.api.workstation.ECOWorkstationRecipeAdapters;
import cn.dancingsnow.neoecoae.platform.recipe.SizedFluidIngredient;
import cn.dancingsnow.neoecoae.platform.recipe.SizedIngredient;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationRecipe;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The L1 processor assembler as an eco workstation module: one card of ours, inserted into eco's large
 * integrated working station, makes this addon's processor-assembly recipes craftable there.
 *
 * <p>Both halves are eco 20.5.11's public addon doors. {@code ECOWorkstationModules.register} declares
 * our own module id so the workstation's pattern provider can select our recipes, and
 * {@code ECOWorkstationRecipeAdapters.register} converts every {@link ProcessorAssemblerRecipe} into a
 * {@link LargeWorkstationRecipe} that eco's large station can execute. Without the module registration our
 * recipe type falls into eco's {@code OTHER} catch-all, which grants nothing; without the adapter a
 * declared module has no recipes behind it. Hence both registrations are one change.</p>
 *
 * <p>{@code RECIPE_SCALE} matches the batch our patterns are encoded at on this machine: 64 runs per
 * workstation pattern execution, with inputs, item output and fluid output all scaled by it. One AE per
 * run; the adapted recipe states {@link #RECIPE_SCALE} runs and its energy is scaled with it, so the
 * per-item price holds and a smaller pattern is not silently accepted.</p>
 *
 * <p>The 1.20.1 differences from the 1.21.1 reference are all engine-level: {@code Recipe} carries no
 * {@code RecipeHolder}, eco's platform {@code SizedIngredient} / {@code SizedFluidIngredient} replace
 * NeoForge's, and {@link ProcessorAssemblerRecipe#output()} replaces {@code result()}.</p>
 */
public final class ProcessorAssemblyWorkstationSupport {
    /** eco refuses {@code neoecoae} here on purpose: modules are named by the addon that owns them. */
    public static final ResourceLocation MODULE_ID = id("processor_assembly");
    /** Must equal the recipe type our recipes report, or eco rejects the adapted recipe by identity. */
    private static final ResourceLocation SOURCE_TYPE = sourceType();
    /** eco ORs 0xFF000000 onto this number in its panel, so the alpha byte must not be carried. */
    static final int MODULE_COLOR = Registration.NAME_THEME_TIER_L1 & 0xFFFFFF;
    /** How many runs of one of our recipes a single workstation pattern execution carries. */
    public static final int RECIPE_SCALE = 64;
    private static final int ENERGY_PER_RUN = 1;
    private static final int ENERGY_AE = ENERGY_PER_RUN * RECIPE_SCALE;
    /** Display and ordering only: eco's station writes its batch's own processingTicks. */
    private static final int PROCESSING_TICKS = 100;

    static final String TITLE_KEY = "gui.neoecoprototype1201.workstation.module.processor_assembly";
    static final String SHORT_TITLE_KEY = "gui.neoecoprototype1201.workstation.module_short.processor_assembly";
    /** eco's panel draws these with (0, 0, 15, 15) and (0, 0, 28, 28) respectively. */
    static final ResourceLocation ICON_TEXTURE =
            id("textures/gui/workstation/processor_assembly_icon.png");
    static final ResourceLocation CIRCUIT_TEXTURE =
            id("textures/gui/workstation/processor_assembly_circuit.png");
    /**
     * The formed controller's appearance while this card is installed. eco 20.5.11's
     * {@code WorkstationModuleBakedModel.additionalModels} registers both standalone models from the
     * module record, and its {@code WorkstationSpriteSource} bakes the {@code colored/l1/*} textures
     * from our colormap entry in {@code assets/minecraft/atlases/blocks.json}.
     */
    static final ResourceLocation IDLE_MODEL = id("block/workstation/controller_off");
    static final ResourceLocation WORKING_MODEL = id("block/workstation/controller_on");

    private ProcessorAssemblyWorkstationSupport() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Prototype1201.MOD_ID, path);
    }

    private static ResourceLocation sourceType() {
        ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(
                Registration.PROCESSOR_ASSEMBLER_TYPE.get());
        if (type == null) {
            throw new IllegalStateException("Missing eco-side recipe type for the L1 processor assembler");
        }
        return type;
    }

    /** Called from commonSetup alongside the other eco extension registrations. */
    public static void register() {
        ResourceLocation card = BuiltInRegistries.ITEM.getKey(
                Registration.PROCESSOR_ASSEMBLY_WORKSTATION_CARD.get());
        ECOWorkstationModules.register(100, new ECOWorkstationModules.Module(MODULE_ID, card,
                Set.of(SOURCE_TYPE), Component.translatable(TITLE_KEY),
                Component.translatable(SHORT_TITLE_KEY), MODULE_COLOR,
                ICON_TEXTURE, CIRCUIT_TEXTURE, IDLE_MODEL, WORKING_MODEL));
        ECOWorkstationRecipeAdapters.register(MODULE_ID, 100, SOURCE_TYPE,
                (recipe, registries) -> adapt(recipe));
    }

    /**
     * One processor-assembly recipe, stated as a workstation contract: every ingredient and both output
     * halves multiplied by {@link #RECIPE_SCALE}. Returns null for anything that is not our recipe.
     */
    static LargeWorkstationRecipe adapt(Recipe<?> recipe) {
        if (!(recipe instanceof ProcessorAssemblerRecipe processor) || !isL1Recipe(recipe.getId())) {
            return null;
        }
        List<SizedIngredient> inputs = new ArrayList<>(processor.ingredients().size());
        for (Ingredient ingredient : processor.ingredients()) {
            if (ingredient.isEmpty()) {
                return null;
            }
            inputs.add(new SizedIngredient(ingredient, RECIPE_SCALE));
        }
        ItemStack result = processor.hasItemOutput() ? processor.output() : ItemStack.EMPTY;
        if (processor.hasItemOutput()) {
            result.setCount(Math.multiplyExact(result.getCount(), RECIPE_SCALE));
        }
        FluidStack fluidResult = processor.hasFluidOutput()
                ? new FluidStack(processor.fluidResult().getFluid(),
                        Math.multiplyExact(processor.fluidResult().getAmount(), RECIPE_SCALE))
                : FluidStack.EMPTY;
        var display = new IntegratedWorkingStationRecipe(inputs,
                new SizedFluidIngredient(
                        cn.dancingsnow.neoecoae.platform.recipe.FluidIngredient.empty(), 1),
                result, fluidResult, ENERGY_AE);
        return new LargeWorkstationRecipe(recipe.getId(), display, ENERGY_AE, List.of(), SOURCE_TYPE)
                .processing(PROCESSING_TICKS, 0, false);
    }

    /** Mirrors 1.21.1's L1/EC9 family split; this line files all its processor recipes under L1. */
    public static boolean isL1Recipe(ResourceLocation id) {
        return !id.getPath().startsWith("ec9_processor_assembler/");
    }
}
