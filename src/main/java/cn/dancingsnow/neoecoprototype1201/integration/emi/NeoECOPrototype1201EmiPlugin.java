package cn.dancingsnow.neoecoprototype1201.integration.emi;

import cn.dancingsnow.neoecoae.integration.emi.NeoECOAEEmiPlugin;
import cn.dancingsnow.neoecoae.integration.emi.recipe.MultiblockEmiRecipe;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig;
import cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyComputationDefinition;
import cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyCraftingDefinition;
import cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyStorageDefinition;
import cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipe;
import cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipes;
import cn.dancingsnow.neoecoprototype1201.registration.ModRegistration;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/**
 * EMI counterpart of the JEI plugin: the processor assembler's recipe pages, its workstations, the
 * encode hint, and this line's three L1 multiblocks handed to eco's own multiblock category.
 *
 * <p>The three structures are deliberately absent from {@code NEMultiBlocks.DEFINITIONS} - joining
 * that list runs eco's class initialiser before its server config loads and leaves its own definitions
 * with a broken build range. So eco's EMI plugin never sees them; we add them here, exactly as the JEI
 * plugin does, without touching that list.</p>
 *
 * <p>AGENTS §2 boundary: this class only {@code implements} EMI's plugin interface (an interface is
 * lazily resolved, the same shape as our JEI plugin) and every EMI type lives in a method body. It
 * never extends an EMI class, so a pack without EMI can still force-load the class while building
 * Forge's event table. EMI itself only instantiates it when EMI is present.</p>
 */
@EmiEntrypoint
public final class NeoECOPrototype1201EmiPlugin implements EmiPlugin {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Prototype1201.MOD_ID, path);
    }

    private static EmiStack of(Item item) {
        return EmiStack.of(item);
    }

    @Override
    public void register(EmiRegistry registry) {
        Item plainAssembler = ModRegistration.SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK.get().asItem();
        Item ec9Assembler = ModRegistration.EC9_PROCESSOR_ASSEMBLER_BLOCK.get().asItem();
        EmiRecipeCategory plainCategory = new EmiRecipeCategory(id("processor_assembler"), of(plainAssembler));
        EmiRecipeCategory ec9Category = new EmiRecipeCategory(id("ec9_processor_assembler"), of(ec9Assembler));
        registry.addCategory(plainCategory);
        registry.addCategory(ec9Category);
        registry.addWorkstation(plainCategory, of(plainAssembler));
        registry.addWorkstation(ec9Category, of(ec9Assembler));
        // The pigmee machine shares the L1 recipe family, so it sits in the L1 category as a
        // workstation; gated on the crossover family's registration.
        if (cn.dancingsnow.neoecoprototype1201.Registration.pigmeeCompatLoaded()) {
            registry.addWorkstation(plainCategory,
                    of(ModRegistration.PIGMEE_ASSEMBLER_BLOCK.get().asItem()));
        }

        registry.addCategory(NeoECOAEEmiPlugin.MULTIBLOCK);
        registry.addRecipe(new MultiblockEmiRecipe(SimplifyStorageDefinition.L1));
        registry.addRecipe(new MultiblockEmiRecipe(SimplifyComputationDefinition.L1));
        registry.addRecipe(new MultiblockEmiRecipe(SimplifyCraftingDefinition.L1));
        registry.addWorkstation(NeoECOAEEmiPlugin.MULTIBLOCK,
                of(ModRegistration.SIMPLIFY_STORAGE_CONTROLLER_BLOCK.get().asItem()));
        registry.addWorkstation(NeoECOAEEmiPlugin.MULTIBLOCK,
                of(ModRegistration.SIMPLIFY_COMPUTATION_SYSTEM_BLOCK.get().asItem()));
        registry.addWorkstation(NeoECOAEEmiPlugin.MULTIBLOCK,
                of(ModRegistration.SIMPLIFY_CRAFTING_SYSTEM_BLOCK.get().asItem()));

        registry.addRecipe(new EmiInfoRecipe(
                List.of(of(plainAssembler)),
                List.of(Component.translatable("jei." + Prototype1201.MOD_ID + ".processor_assembler.encode_hint")),
                id("processor_assembler_info")));

        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        // Inscriber-derived recipes are already injected into the manager by
        // ProcessorAssemblerRecipeReloadListener after tags are bound, so showing them again here
        // would double every derived entry.
        List<ProcessorAssemblerRecipe> declared =
                level.getRecipeManager().getAllRecipesFor(Registration.PROCESSOR_ASSEMBLER_TYPE.get());
        List<ProcessorAssemblerRecipe> enabled = declared.stream()
                .filter(recipe -> !recipe.hasItemOutput()
                        || !NeoECOPrototypeServerConfig.isProcessorRecipeDisabled(recipe.output().getItem()))
                .toList();
        addRecipes(registry, plainCategory, enabled);
        addRecipes(registry, ec9Category, enabled);
    }

    private static void addRecipes(EmiRegistry registry, EmiRecipeCategory category,
                                   List<ProcessorAssemblerRecipe> recipes) {
        for (ProcessorAssemblerRecipe recipe : recipes) {
            EmiRecipe emi = new ProcessorAssemblerEmiRecipe(category, recipe);
            registry.addRecipe(emi);
        }
    }
}
