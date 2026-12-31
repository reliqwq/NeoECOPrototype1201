package cn.dancingsnow.neoecoprototype1201.recipe;

import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;

/**
 * Injects inscriber-derived processor recipes once registry tags are bound to the manager.
 *
 * <p>Running after {@code TagsUpdatedEvent.SERVER_DATA_LOAD} is essential: on 1.20.1,
 * {@code MinecraftServer.reloadResources} runs every reload listener (including {@code RecipeManager.apply})
 * before {@code ReloadableServerResources.updateRegistryTags}, and {@code Ingredient.getItems()} caches its
 * first result forever. Deriving while tags are still empty would freeze tag ingredients such as
 * {@code c:silicon} and {@code c:ingots/gold} into {@code minecraft:barrier} for the whole server lifetime.
 * This event fires right after {@code bindTags} and before {@code PlayerList.reloadResources} sends the
 * recipe packet to clients, so derived recipes travel through the normal sync and clients must not derive
 * them a second time.</p>
 *
 * <p>The initial {@code WorldLoader} data load happens before server configs are loaded, so reading our
 * config there throws in dev. {@link #onAddReloadListener} captures the current
 * {@link ReloadableServerResources} (1.20.1's {@code ServerLifecycleHooks.getCurrentServer()} is still null
 * at that point) and {@link #onServerAboutToStart} does the first injection once config is available.
 * Later {@code /reload} passes run through {@link #onTagsUpdated}. Both paths call {@link #applyTo}, which
 * is idempotent on stable derived ids and removes stale additions when derivation is switched off.</p>
 */
public final class ProcessorAssemblerRecipeReloadListener {
    private static ReloadableServerResources resources;

    private ProcessorAssemblerRecipeReloadListener() {
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        resources = event.getServerResources();
    }

    public static void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            return;
        }
        // Before ServerAboutToStartEvent, server configs are not loaded yet; that hook does the first pass.
        if (ServerLifecycleHooks.getCurrentServer() == null) {
            return;
        }
        ReloadableServerResources current = resources;
        if (current != null) {
            applyTo(current.getRecipeManager());
        }
    }

    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        applyTo(event.getServer().getRecipeManager());
    }

    /** Also used by reload tests to run the tag-bound stage directly on a fresh manager. */
    public static void applyTo(RecipeManager manager) {
        String prefix = Prototype1201.MOD_ID + ":derived/inscriber/";
        boolean enabled = NeoECOPrototypeServerConfig.DERIVE_PROCESSOR_RECIPES_FROM_INSCRIBER.get();
        List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(recipe -> recipe.getId().toString().startsWith(prefix));
        if (!enabled) {
            manager.replaceRecipes(recipes);
            return;
        }
        List<Recipe<?>> derived = ProcessorAssemblerRecipes.derivedRecipes(manager);
        org.slf4j.LoggerFactory.getLogger(ProcessorAssemblerRecipeReloadListener.class)
                .info("Tags bound: injected {} inscriber-derived processor recipes", derived.size());
        for (Recipe<?> recipe : derived) {
            recipes.removeIf(existing -> existing.getId().equals(recipe.getId()));
            recipes.add(recipe);
        }
        manager.replaceRecipes(recipes);
    }
}
