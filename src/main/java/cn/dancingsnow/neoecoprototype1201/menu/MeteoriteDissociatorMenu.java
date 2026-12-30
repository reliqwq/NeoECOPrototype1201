package cn.dancingsnow.neoecoprototype1201.menu;

import appeng.api.inventories.InternalInventory;
import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantic;
import appeng.menu.SlotSemantics;
import appeng.menu.interfaces.IProgressProvider;
import appeng.menu.locator.MenuLocator;
import appeng.menu.locator.MenuLocators;
import appeng.menu.slot.AppEngSlot;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.blockentity.dissociation.MeteoriteDissociatorBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/** The dissociator's 1.20.1-native menu: the LDLib2 panel on 1.21.1 does not exist on this engine. */
public class MeteoriteDissociatorMenu extends AEBaseMenu implements IProgressProvider {
    public static final SlotSemantic CATALYST = new SlotSemantic("catalyst", false);

    public static MeteoriteDissociatorMenu fromNetwork(int windowId, Inventory inv, FriendlyByteBuf buf) {
        MenuLocator locator = MenuLocators.readFromPacket(buf);
        MeteoriteDissociatorBlockEntity host = locator.locate(inv.player, MeteoriteDissociatorBlockEntity.class);
        if (host == null) {
            throw new IllegalStateException("Could not find a meteorite dissociator to open "
                    + Registration.METEORITE_DISSOCIATOR_MENU.getId());
        }
        return new MeteoriteDissociatorMenu(Registration.METEORITE_DISSOCIATOR_MENU.get(), windowId, inv, host);
    }

    public MeteoriteDissociatorMenu(MenuType<?> type, int id, Inventory playerInventory,
                                    MeteoriteDissociatorBlockEntity host) {
        super(type, id, playerInventory, host);
        addSlot(new AppEngSlot(host.getInputInventory(), 0), SlotSemantics.MACHINE_INPUT);
        addSlot(new AppEngSlot(host.getCatalystInventory(), 0), CATALYST);
        InternalInventory outputs = host.getOutputInventory();
        for (int slot = 0; slot < MeteoriteDissociatorBlockEntity.OUTPUT_SLOTS; slot++) {
            addSlot(new AppEngSlot(outputs, slot), SlotSemantics.MACHINE_OUTPUT);
        }
        createPlayerInventorySlots(playerInventory);
    }

    @Override
    public int getCurrentProgress() {
        return ((MeteoriteDissociatorBlockEntity) getTarget()).getProgress();
    }

    @Override
    public int getMaxProgress() {
        return ((MeteoriteDissociatorBlockEntity) getTarget()).getTotalProgress();
    }

    public FluidPreview coolant() {
        return new FluidPreview(((MeteoriteDissociatorBlockEntity) getTarget()).getCoolantTank().getFluid(),
                MeteoriteDissociatorBlockEntity.TANK_CAPACITY);
    }

    public FluidPreview solution() {
        return new FluidPreview(((MeteoriteDissociatorBlockEntity) getTarget()).getSolutionTank().getFluid(),
                MeteoriteDissociatorBlockEntity.TANK_CAPACITY);
    }

    public record FluidPreview(net.minecraftforge.fluids.FluidStack stack, int capacity) {
    }
}
