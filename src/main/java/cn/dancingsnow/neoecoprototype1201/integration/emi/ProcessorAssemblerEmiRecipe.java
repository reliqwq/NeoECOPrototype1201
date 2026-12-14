package cn.dancingsnow.neoecoprototype1201.integration.emi;

import cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Puts a processor-assembly recipe on EMI's screen. The recipe itself has no shape - three or four
 * one-unit ingredients, assigned one-to-one in any order - so the layout mirrors the JEI category's
 * flat row of slots rather than a crafting grid.
 *
 * <p>Fluid-only recipes are shown with the fluid stack as the single output: the assembler accepts
 * them, and leaving the output slot empty would make the page look broken.</p>
 */
public final class ProcessorAssemblerEmiRecipe implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final ResourceLocation id;
    private final List<EmiIngredient> inputs;
    private final List<EmiStack> outputs;

    public ProcessorAssemblerEmiRecipe(EmiRecipeCategory category, ProcessorAssemblerRecipe recipe) {
        this.category = category;
        this.id = recipe.getId();
        this.inputs = recipe.ingredients().stream().map(EmiIngredient::of).toList();
        if (recipe.hasItemOutput()) {
            this.outputs = List.of(EmiStack.of(recipe.output()));
        } else if (recipe.hasFluidOutput()) {
            this.outputs = List.of(EmiStack.of(recipe.fluidResult().getFluid(), recipe.fluidResult().getAmount()));
        } else {
            this.outputs = List.of();
        }
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public int getDisplayWidth() {
        return 136;
    }

    @Override
    public int getDisplayHeight() {
        return 30;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        int count = Math.min(inputs.size(), ProcessorAssemblerRecipe.MAX_INPUTS);
        for (int slot = 0; slot < count; slot++) {
            widgets.addSlot(inputs.get(slot), slot * 21, 6);
        }
        widgets.addFillingArrow(count * 21 + 4, 6, 2000);
        int outputX = count * 21 + 30;
        for (EmiStack output : outputs) {
            widgets.addSlot(output, outputX, 6).large(true).recipeContext(this);
            outputX += 22;
        }
    }
}
