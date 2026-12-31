package cn.dancingsnow.neoecoprototype1201.client;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.ProgressBar;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.menu.ProcessorAssemblerMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The assembler's screen: AE2's molecular-assembler layout, drawn from a style file of our own.
 *
 * <p>The style has to be ours because it carries the dialog title, and the title is the point: AE2's file
 * names {@code gui.ae2.MolecularAssembler}, so reusing it would label this machine 分子装配室 - the same
 * identity leak the crafting-status list had. AE2's own {@code StyleManager} resolves every style path
 * against AE2's namespace ({@code AppEng.makeId}), so the file is read here, from our namespace, rather than
 * through {@code InitScreens}.</p>
 */
public class ProcessorAssemblerScreen extends UpgradeableScreen<ProcessorAssemblerMenu> {
    /**
     * The pigmee machine opens with the pink style ({@code screens/pigmee_processor_assembler.json}),
     * the recolour following the PigmeeCraft team's pink AE2 GUIs; L1 and EC9 keep the grey original.
     * The slot geometry is identical between the two styles, only the textures and title differ.
     */
    private static final java.util.Map<cn.dancingsnow.neoecoprototype1201.blockentity.crafting
            .SimplifyStonecuttingAssemblerBlockEntity.Family, ResourceLocation> STYLES =
            java.util.Map.of(cn.dancingsnow.neoecoprototype1201.blockentity.crafting
                            .SimplifyStonecuttingAssemblerBlockEntity.Family.PIGMEE,
                    ResourceLocation.fromNamespaceAndPath(Prototype1201.MOD_ID,
                            "screens/pigmee_processor_assembler.json"));

    /** The grey original, used by every family without a style of its own. */
    private static final ResourceLocation DEFAULT_STYLE =
            ResourceLocation.fromNamespaceAndPath(Prototype1201.MOD_ID, "screens/processor_assembler.json");
    private static final Logger LOGGER = LoggerFactory.getLogger("neoeco1201-assembler-screen");

    /**
     * Parsed once, the way AE2 caches its own styles: a style is immutable data. A missing or malformed file
     * shows up here as the exception naming the path, at the moment a player right-clicks the machine.
     */
    private static final java.util.Map<cn.dancingsnow.neoecoprototype1201.blockentity.crafting
            .SimplifyStonecuttingAssemblerBlockEntity.Family, ScreenStyle> CACHED_STYLES =
            new java.util.EnumMap<>(cn.dancingsnow.neoecoprototype1201.blockentity.crafting
                    .SimplifyStonecuttingAssemblerBlockEntity.Family.class);

    private final ProcessorAssemblerMenu assemblerMenu;
    private final ProgressBar progressBar;

    public ProcessorAssemblerScreen(ProcessorAssemblerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, sharedStyle(assemblerFamily(menu)));
        assemblerMenu = menu;
        // The style is synced art from the 1.21.1 line and can only name one of our two machines, so the
        // EC9 tile would open a panel carrying its sibling's name. AE2 15.4.10 leaves this hook protected
        // (1.21.1 has to ship the title in the file because there it is private), so the title comes from
        // the host itself here.
        Component machineTitle = menu.getHost().getMachineTitle();
        setTextContent(TEXT_ID_DIALOG_TITLE, machineTitle);
        LOGGER.info("opened {} as '{}' at {}", menu.getHost().getClass().getSimpleName(),
                machineTitle.getString(), menu.getHost().getBlockPos());
        progressBar = new ProgressBar(menu, style.getImage("progressBar"), ProgressBar.Direction.VERTICAL);
        widgets.add("progressBar", progressBar);
    }

    /** The style is immutable data, so a family shares one cached copy across every open window. */
    private static ScreenStyle sharedStyle(cn.dancingsnow.neoecoprototype1201.blockentity.crafting
                                                   .SimplifyStonecuttingAssemblerBlockEntity.Family family) {
        ResourceLocation stylePath = STYLES.getOrDefault(family, DEFAULT_STYLE);
        ScreenStyle cached = CACHED_STYLES.get(family);
        if (cached == null) {
            try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(stylePath)) {
                ScreenStyle loaded = ScreenStyle.GSON.fromJson(reader, ScreenStyle.class);
                loaded.validate();
                CACHED_STYLES.put(family, loaded);
                cached = loaded;
                LOGGER.info("loaded assembler style {}", stylePath);
            } catch (Exception e) {
                throw new IllegalStateException("Could not load assembler screen style " + stylePath, e);
            }
        }
        return cached;
    }

    private static cn.dancingsnow.neoecoprototype1201.blockentity.crafting
            .SimplifyStonecuttingAssemblerBlockEntity.Family assemblerFamily(
            ProcessorAssemblerMenu menu) {
        // The menu's host is already our assembler class; AE2's AEBaseMenu only widens it to a
        // BlockEntity, which is why the instanceof above read as a redundant pattern to javac.
        return ((cn.dancingsnow.neoecoprototype1201.blockentity.crafting
                .SimplifyStonecuttingAssemblerBlockEntity) menu.getHost()).getFamily();
    }

    /**
     * Drops the parsed copy. A style is immutable data, so without this the first read outlives every reload
     * and a resource pack could never override our assembler layout - the same reason AE2 keeps a listener of
     * its own for {@code StyleManager}'s cache.
     */
    public static void forgetStyle() {
        boolean hadCachedStyle = !CACHED_STYLES.isEmpty();
        CACHED_STYLES.clear();
        LOGGER.info("discarded assembler style cache (hadCachedStyle={})", hadCachedStyle);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        int max = assemblerMenu.getMaxProgress();
        progressBar.setFullMsg(Component.literal(max > 0 ? assemblerMenu.getCurrentProgress() * 100 / max + "%"
                : "0%"));
    }
}
