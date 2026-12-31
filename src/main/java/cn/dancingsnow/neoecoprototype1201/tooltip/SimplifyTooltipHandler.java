package cn.dancingsnow.neoecoprototype1201.tooltip;

import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.Registration;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import java.util.Map;

/**
 * Appends the addon's own description lines to selected items, matching 1.21.1's
 * {@code SimplifyTooltipHandler}.
 *
 * <p>Doing this through {@link ItemTooltipEvent} instead of overriding {@code appendHoverText} keeps
 * every description in one place and avoids subclassing items created through shared registration
 * helpers. The text lives in the language files, so only the key suffix is referenced here, and the
 * item lookup goes by registry path so it works for every registration table on this line.</p>
 */
public final class SimplifyTooltipHandler {
    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("pigmee_storage_cell", "item." + Prototype1201.MOD_ID + ".pigmee_storage_cell.desc"),
            Map.entry("pigmee_portable_storage_cell",
                    "item." + Prototype1201.MOD_ID + ".pigmee_portable_storage_cell.desc"),
            Map.entry("pigmee_processor_assembler",
                    "item." + Prototype1201.MOD_ID + ".pigmee_processor_assembler.desc"),
            Map.entry("pigmee_storage_matrix_housing",
                    "item." + Prototype1201.MOD_ID + ".pigmee_storage_matrix_housing.desc"),
            Map.entry("simplify_concrete_storage_cell",
                    "item." + Prototype1201.MOD_ID + ".simplify_concrete_storage_cell.desc"),
            Map.entry("all_items_creative_cell",
                    "item." + Prototype1201.MOD_ID + ".all_items_creative_cell.desc"),
            Map.entry("pattern_generator", "item." + Prototype1201.MOD_ID + ".pattern_generator.desc"),
            Map.entry("simplify_small_bulk_storage_cell",
                    "item." + Prototype1201.MOD_ID + ".simplify_small_bulk_storage_cell.desc"),
            Map.entry("simplify_storage_component_4m",
                    "item." + Prototype1201.MOD_ID + ".simplify_storage_component_4m.desc"),
            Map.entry("simplify_structure_expansion_card",
                    "item." + Prototype1201.MOD_ID + ".simplify_structure_expansion_card.desc"),
            Map.entry("backup_drive", "item." + Prototype1201.MOD_ID + ".backup_drive.desc"),
            Map.entry("migration_drive_creative",
                    "item." + Prototype1201.MOD_ID + ".migration_drive_creative.desc"),
            Map.entry("fumo_doll_yang120_cpu",
                    "item." + Prototype1201.MOD_ID + ".fumo_doll_yang120_cpu.desc"),
            Map.entry("simplify_crafting_unit",
                    "item." + Prototype1201.MOD_ID + ".simplify_crafting_unit.desc"),
            Map.entry("simplify_stonecutting_assembler",
                    "item." + Prototype1201.MOD_ID + ".simplify_stonecutting_assembler.desc"),
            Map.entry("ec9_processor_assembler",
                    "item." + Prototype1201.MOD_ID + ".ec9_processor_assembler.desc"),
            Map.entry("simplify_storage_interface",
                    "item." + Prototype1201.MOD_ID + ".simplify_storage_interface.desc"),
            Map.entry("simplify_computation_interface",
                    "item." + Prototype1201.MOD_ID + ".simplify_computation_interface.desc"),
            Map.entry("simplify_crafting_interface",
                    "item." + Prototype1201.MOD_ID + ".simplify_crafting_interface.desc"));

    private SimplifyTooltipHandler() {
    }

    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!Prototype1201.MOD_ID.equals(id.getNamespace())) {
            return;
        }
        String key = DESCRIPTIONS.get(id.getPath());
        if (key == null) {
            return;
        }
        if ("migration_drive_creative".equals(id.getPath())) {
            // Same purple the disk's name wears, so the line reads as part of the item rather than a note.
            event.getToolTip().add(Component.translatable(key)
                    .withStyle(style -> style.withColor(Registration.NAME_THEME_TIER_L9)));
        } else if ("fumo_doll_yang120_cpu".equals(id.getPath())
                || "simplify_crafting_unit".equals(id.getPath())) {
            // Blue like the plushie's and the CPU block's own name, so the numbers read as part of the item.
            event.getToolTip().add(Component.translatable(key).withStyle(ChatFormatting.BLUE));
        } else if ("simplify_structure_expansion_card".equals(id.getPath())) {
            // § codes in a language file are not parsed here - translatable routes through
            // FormattedText.of(String), which keeps them as glyphs. Colour by line shape instead:
            // a [Group] header in yellow, the body in grey.
            for (String line : TooltipLines.split(Component.translatable(key).getString())) {
                ChatFormatting colour = line.startsWith("[") ? ChatFormatting.YELLOW : ChatFormatting.GRAY;
                event.getToolTip().add(Component.literal(line).withStyle(colour));
            }
        } else if ("pigmee_storage_cell".equals(id.getPath())) {
            // The first line says the matrix fits an ME Drive, then a blank line and the signature;
            // pink just the pigmee's name inside the otherwise grey description.
            for (String line : TooltipLines.split(Component.translatable(key).getString())) {
                event.getToolTip().add(PigmeePink.tint(line, ChatFormatting.GRAY));
            }
        } else {
            // One component per line: the renderer draws a newline inside a component as a glyph box
            // instead of breaking the row.
            for (String line : TooltipLines.split(Component.translatable(key).getString())) {
                event.getToolTip().add(Component.literal(line).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    /**
     * Deliberately empty since 2026-12-31, matching 1.21.1's final call on issue #24: the Unicode-font
     * unification experiment started as a global pass (it flipped other mods' tooltips), was narrowed to
     * our own items, then to their description lines, and finally removed outright when the thin font on
     * every remaining line was rejected too. This empty stub keeps the "never touch tooltip fonts" guard
     * anchored to a real registration site; do not reintroduce font rewrites here.
     */
    public static void onItemTooltipFont(ItemTooltipEvent event) {
    }
}
