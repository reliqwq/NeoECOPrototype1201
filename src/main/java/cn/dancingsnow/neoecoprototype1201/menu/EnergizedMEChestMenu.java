package cn.dancingsnow.neoecoprototype1201.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.locator.MenuLocator;
import appeng.menu.locator.MenuLocators;
import appeng.menu.slot.AppEngSlot;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCellSettings;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.blockentity.storage.EnergizedMEChestBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * The single cell slot menu of our ME chests. On 1.20.1 the type is built with
 * {@code IForgeMenuType.create} and the opener is installed in {@code Prototype1201#commonSetup}, the same
 * shape as our other machine menus.
 */
public class EnergizedMEChestMenu extends AEBaseMenu {
    private static final String OPEN_CELL_WORKBENCH = "open_cell_workbench";

    public static EnergizedMEChestMenu fromNetwork(int windowId, Inventory inv, FriendlyByteBuf buf) {
        MenuLocator locator = MenuLocators.readFromPacket(buf);
        EnergizedMEChestBlockEntity host = locator.locate(inv.player, EnergizedMEChestBlockEntity.class);
        if (host == null) {
            throw new IllegalStateException("Could not find an Energized ME Chest to open "
                    + Registration.ENERGIZED_ME_CHEST_MENU.getId());
        }
        EnergizedMEChestMenu menu = new EnergizedMEChestMenu(Registration.ENERGIZED_ME_CHEST_MENU.get(),
                windowId, inv, host);
        menu.setLocator(locator);
        menu.setReturnedFromSubScreen(buf.readBoolean());
        return menu;
    }

    public EnergizedMEChestMenu(MenuType<?> type, int id, Inventory playerInventory,
                                EnergizedMEChestBlockEntity host) {
        super(type, id, playerInventory, host);
        registerClientAction(OPEN_CELL_WORKBENCH, this::requestCellWorkbench);
        addSlot(new EnergizedMECellSlot(host, 0), SlotSemantics.STORAGE_CELL);
        createPlayerInventorySlots(playerInventory);
    }

    public void sendCellWorkbenchRequest() {
        sendClientAction(OPEN_CELL_WORKBENCH);
    }

    public void requestCellWorkbench() {
        Player player = getPlayer();
        EnergizedMEChestBlockEntity host = (EnergizedMEChestBlockEntity) getTarget();
        if (player instanceof ServerPlayer && stillValid(player)
                && host.canPlayerInteract(player) && ECOStorageCellSettings.canConfigure(host.getCell())) {
            // eco 20.5.11 has no cell-workbench open hook for external drives; the priority/config button
            // still opens the cell menu, and the player can take the cell to a workbench to configure it.
            host.openCellMenu(player);
        } else {
            player.displayClientMessage(Component.translatable(
                    "message.neoecoprototype1201.energized_me_chest.no_cell"), true);
        }
    }

    private static final class EnergizedMECellSlot extends AppEngSlot {
        private final EnergizedMEChestBlockEntity host;

        private EnergizedMECellSlot(EnergizedMEChestBlockEntity host, int slot) {
            super(host.getCellSlotInventory(), slot);
            this.host = host;
            setIcon(null);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return host.acceptsCell(stack);
        }
    }
}
