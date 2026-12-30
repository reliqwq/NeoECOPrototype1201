package cn.dancingsnow.neoecoprototype1201.menu;

import appeng.api.inventories.InternalInventory;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.interfaces.IProgressProvider;
import appeng.menu.locator.MenuLocators;
import appeng.menu.locator.MenuLocator;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.blockentity.crafting.SimplifyStonecuttingAssemblerBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;

/**
 * The L1 processor assembler's menu: AE2's molecular-assembler layout without the encoded-pattern slot,
 * so this machine cannot be handed a plain AE2 crafting pattern. The nine grid slots are real input slots:
 * the player drops materials in and the machine matches them against a recipe on its own, no AE2 pattern
 * required. A regular {@code AppEngSlot} writes through to the slot's inventory and lets the player take
 * leftovers back, which is exactly the hand-fed behaviour wanted here.
 *
 * <p>Going through AE2's own menu class is not an option: its constructor names
 * {@code MolecularAssemblerMenu.TYPE} as its own type, and Forge 1.20.1 puts
 * {@code AbstractContainerMenu.getType()} on the wire ({@code NetworkHooks.openScreen}, offset 142), so a
 * subclass of AE2's menu would still be sent - and opened - as AE2's machine.</p>
 */
public class ProcessorAssemblerMenu extends UpgradeableMenu<SimplifyStonecuttingAssemblerBlockEntity>
        implements IProgressProvider {
    private static final int GRID_SLOTS = 9;
    /** The standalone block entity's output inventory has a single slot. */
    private static final int OUTPUT_SLOT = 0;

    private final SimplifyStonecuttingAssemblerBlockEntity assembler;
    /** Slot 2 is free in UpgradeableMenu (which uses 0, 1, 5, 6); the client progress bar reads this. */
    @GuiSync(2)
    private int craftProgress;

    public ProcessorAssemblerMenu(int id, Inventory inv, SimplifyStonecuttingAssemblerBlockEntity host) {
        super(Registration.PROCESSOR_ASSEMBLER_MENU.get(), id, inv, host);
        assembler = host;
    }

    @Override
    protected void setupConfig() {
        super.setupConfig();
        // setupConfig runs from the super constructor, before this.assembler is assigned.
        SimplifyStonecuttingAssemblerBlockEntity host =
                (SimplifyStonecuttingAssemblerBlockEntity) getHost();
        InternalInventory inventory = host.getManualGrid();
        for (int slot = 0; slot < GRID_SLOTS; slot++) {
            addSlot(new appeng.menu.slot.AppEngSlot(inventory, slot), SlotSemantics.MACHINE_CRAFTING_GRID);
        }
        addSlot(new AssemblerOutputSlot(host, host.getOutputInventory(), OUTPUT_SLOT),
                SlotSemantics.MACHINE_OUTPUT);
    }

    /**
     * AE2's {@code MolecularAssemblerMenu} implements this for its own grid slots; the same numbers drive
     * the vertical progress bar drawn from our style file.
     */
    @Override
    public void broadcastChanges() {
        craftProgress = assembler.getCraftingProgress();
        super.broadcastChanges();
    }

    @Override
    public int getCurrentProgress() {
        return craftProgress;
    }

    @Override
    public int getMaxProgress() {
        return 100;
    }

    /**
     * Builds the menu on whichever side received the open packet, reading the two values AE2's own
     * {@code MenuTypeBuilder} writes: the locator that names the machine, then the sub-screen flag.
     */
    public static ProcessorAssemblerMenu fromNetwork(int windowId, Inventory inv, FriendlyByteBuf buf) {
        MenuLocator locator = MenuLocators.readFromPacket(buf);
        SimplifyStonecuttingAssemblerBlockEntity host =
                locator.locate(inv.player, SimplifyStonecuttingAssemblerBlockEntity.class);
        if (host == null) {
            throw new IllegalStateException("Could not find a processor assembler to open "
                    + Registration.PROCESSOR_ASSEMBLER_MENU.getId());
        }
        ProcessorAssemblerMenu menu = new ProcessorAssemblerMenu(windowId, inv, host);
        menu.setReturnedFromSubScreen(buf.readBoolean());
        return menu;
    }
}
