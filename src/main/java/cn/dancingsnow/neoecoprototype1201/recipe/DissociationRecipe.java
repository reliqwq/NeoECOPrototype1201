package cn.dancingsnow.neoecoprototype1201.recipe;

import cn.dancingsnow.neoecoprototype1201.Registration;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One dissociation table: what goes in, what can come out, and how the roll is shaped.
 *
 * <p>Products are a JSON object - {@code "item:id": weight} - rather than a positional array, so a
 * reorder can never silently retune every table. Weights are shares normalised to sum to one at load;
 * an empty or all-zero table is refused and named by the recipe manager.
 *
 * <p>The 1.20.1 shape of 1.21.1's record: {@code Recipe<Container>} instead of {@code Recipe<Input>},
 * {@code getId()} instead of a codec-driven id, and a hand-written Gson serializer because this
 * generation's {@code RecipeSerializer} has no {@code codec()}.</p>
 */
public final class DissociationRecipe implements Recipe<Container> {
    public static final double SUM_TOLERANCE = 0.001D;
    public static final int MAX_PRODUCTS = 12;

    private static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger("neoecoprototype1201/dissociation");

    private final ResourceLocation id;
    private final ItemStack input;
    private final Map<Item, Double> weights;
    private final int draws;
    private final int perHit;
    private final FluidStack coolant;
    private final FluidStack solution;
    private final double powerPerRun;
    private final int ticksPerRun;

    public DissociationRecipe(ResourceLocation id, ItemStack input, Map<Item, Double> weights,
                              int draws, int perHit, FluidStack coolant, FluidStack solution,
                              double powerPerRun, int ticksPerRun) {
        if (weights.isEmpty()) {
            throw new IllegalArgumentException("a dissociation table needs at least one product: " + id);
        }
        if (weights.size() > MAX_PRODUCTS) {
            throw new IllegalArgumentException("a dissociation table has " + weights.size()
                    + " products but the machine has " + MAX_PRODUCTS + " output slots: " + id);
        }
        double total = 0.0D;
        for (double weight : weights.values()) {
            if (Double.isNaN(weight)) {
                throw new IllegalArgumentException("a dissociation weight is not a number: " + id);
            }
            total += weight;
        }
        if (total <= 0.0D) {
            throw new IllegalArgumentException("a dissociation table's weights sum to " + total
                    + ", which cannot be turned into shares: " + id);
        }
        if (Math.abs(total - 1.0D) > SUM_TOLERANCE) {
            LOGGER.warn("Dissociation table {} sums to {}, not 1.0; normalising to shares. "
                    + "Weights are shares, so a table written as 1/1/1 means a third each.", id, total);
        }
        Map<Item, Double> shares = new LinkedHashMap<>();
        double running = 0.0D;
        List<Item> keys = List.copyOf(weights.keySet());
        for (int i = 0; i < keys.size(); i++) {
            if (i == keys.size() - 1) {
                shares.put(keys.get(i), Math.max(0.0D, 1.0D - running));
            } else {
                double share = weights.get(keys.get(i)) / total;
                shares.put(keys.get(i), share);
                running += share;
            }
        }
        if (draws <= 0 || perHit <= 0 || ticksPerRun <= 0 || powerPerRun < 0.0D) {
            throw new IllegalArgumentException("invalid dissociation run parameters in " + id);
        }
        this.id = id;
        this.input = input.copy();
        this.weights = Collections.unmodifiableMap(shares);
        this.draws = draws;
        this.perHit = perHit;
        this.coolant = coolant.copy();
        this.solution = solution.copy();
        this.powerPerRun = powerPerRun;
        this.ticksPerRun = ticksPerRun;
    }

    /** How many of each product a roll produced; absent keys were not rolled at all. */
    public Map<Item, Integer> roll(RandomSource source) {
        Map<Item, Integer> counted = new LinkedHashMap<>();
        for (int draw = 0; draw < draws; draw++) {
            double pick = source.nextDouble();
            double walked = 0.0D;
            Item chosen = null;
            for (Map.Entry<Item, Double> entry : weights.entrySet()) {
                walked += entry.getValue();
                if (pick < walked) {
                    chosen = entry.getKey();
                    break;
                }
            }
            if (chosen == null) {
                chosen = lastProduct();
            }
            counted.merge(chosen, perHit, Integer::sum);
        }
        return counted;
    }

    public Item lastProduct() {
        Item last = null;
        for (Item item : weights.keySet()) {
            last = item;
        }
        return last;
    }

    public int maxPerProduct() {
        return draws * perHit;
    }

    @Override
    public boolean matches(Container container, Level level) {
        return !input.isEmpty() && ItemStack.isSameItemSameTags(input, container.getItem(0));
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess registryAccess) {
        return new ItemStack(lastProduct(), perHit);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registryAccess) {
        return input;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return Registration.DISSOCIATION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return Registration.DISSOCIATION_TYPE.get();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.createWithCapacity(1);
        list.add(Ingredient.of(input));
        return list;
    }

    public ItemStack input() {
        return input.copy();
    }

    public Map<Item, Double> weights() {
        return weights;
    }

    public int draws() {
        return draws;
    }

    public int perHit() {
        return perHit;
    }

    public FluidStack coolant() {
        return coolant.copy();
    }

    public FluidStack solution() {
        return solution.copy();
    }

    public double powerPerRun() {
        return powerPerRun;
    }

    public int ticksPerRun() {
        return ticksPerRun;
    }

    public static final class Serializer implements RecipeSerializer<DissociationRecipe> {
        @Override
        public DissociationRecipe fromJson(ResourceLocation recipeId, JsonObject json) {
            ItemStack input = ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "input"));
            JsonObject products = GsonHelper.getAsJsonObject(json, "products");
            Map<Item, Double> weights = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : products.entrySet()) {
                ResourceLocation itemId = new ResourceLocation(entry.getKey());
                Item item = ForgeRegistries.ITEMS.getValue(itemId);
                if (item == null) {
                    throw new JsonParseException("unknown dissociation product " + itemId + " in " + recipeId);
                }
                weights.put(item, entry.getValue().getAsDouble());
            }
            int draws = GsonHelper.getAsInt(json, "draws", 12);
            int perHit = GsonHelper.getAsInt(json, "per_hit", 10);
            FluidStack coolant = parseFluid(GsonHelper.getAsJsonObject(json, "coolant"), recipeId);
            FluidStack solution = parseFluid(GsonHelper.getAsJsonObject(json, "solution"), recipeId);
            double power = GsonHelper.getAsDouble(json, "power", 100000.0D);
            int ticks = GsonHelper.getAsInt(json, "ticks", 200);
            return new DissociationRecipe(recipeId, input, weights, draws, perHit,
                    coolant, solution, power, ticks);
        }

        @Nullable
        @Override
        public DissociationRecipe fromNetwork(ResourceLocation recipeId, FriendlyByteBuf buffer) {
            ItemStack input = buffer.readItem();
            int count = buffer.readVarInt();
            Map<Item, Double> weights = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                weights.put(buffer.readItem().getItem(), buffer.readDouble());
            }
            int draws = buffer.readVarInt();
            int perHit = buffer.readVarInt();
            FluidStack coolant = buffer.readFluidStack();
            FluidStack solution = buffer.readFluidStack();
            double power = buffer.readDouble();
            int ticks = buffer.readVarInt();
            return new DissociationRecipe(recipeId, input, weights, draws, perHit,
                    coolant, solution, power, ticks);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, DissociationRecipe recipe) {
            buffer.writeItem(recipe.input);
            buffer.writeVarInt(recipe.weights.size());
            recipe.weights.forEach((item, weight) -> {
                buffer.writeItem(new ItemStack(item));
                buffer.writeDouble(weight);
            });
            buffer.writeVarInt(recipe.draws);
            buffer.writeVarInt(recipe.perHit);
            buffer.writeFluidStack(recipe.coolant);
            buffer.writeFluidStack(recipe.solution);
            buffer.writeDouble(recipe.powerPerRun);
            buffer.writeVarInt(recipe.ticksPerRun);
        }

        private static FluidStack parseFluid(JsonObject json, ResourceLocation recipeId) {
            ResourceLocation id = new ResourceLocation(GsonHelper.getAsString(json, "id"));
            Fluid fluid = ForgeRegistries.FLUIDS.getValue(id);
            if (fluid == null) {
                throw new JsonParseException("unknown fluid " + id + " in " + recipeId);
            }
            return new FluidStack(fluid, GsonHelper.getAsInt(json, "amount"));
        }
    }
}
