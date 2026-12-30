package cn.dancingsnow.neoecoprototype1201.blockentity.storage;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.Settings;
import appeng.api.config.SortDir;
import appeng.api.config.SortOrder;
import appeng.api.config.ViewItems;
import appeng.api.implementations.blockentities.IMEChest;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.events.GridPowerStorageStateChanged;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.api.storage.SupplierStorage;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.storage.cells.StorageCell;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.IConfigManager;
import appeng.blockentity.ServerTickingBlockEntity;
import appeng.blockentity.grid.AENetworkPowerBlockEntity;
import appeng.helpers.IPriorityHost;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.common.MEStorageMenu;
import appeng.util.inv.AppEngInternalInventory;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.api.storage.IECOCellWorkbenchDrive;
import cn.dancingsnow.neoecoae.api.storage.IECOConfigurableCellDrive;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageCellItem;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.registration.ModRegistration;
import cn.dancingsnow.neoecoprototype1201.block.storage.EnergizedMEChestBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.StringRepresentable;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * The single-cell ME chest behind {@code ec1_me_chest} and {@code energized_me_chest}. It differs from
 * AE2's own chest in three ways: it accepts eco cells as well as AE2 cells, it sources its charge from the
 * grid while also contributing its own buffer, and it reports a five-state display for the chest's lights.
 *
 * <p>The 1.20.1 port of 1.21.1's class swaps {@code AENetworkedPoweredBlockEntity} for
 * {@link AENetworkPowerBlockEntity}, {@code RegistryFriendlyByteBuf} for {@link FriendlyByteBuf}, and
 * drops {@code HolderLookup.Provider} from NBT hooks. eco 20.5.11 names the configurable drive interface
 * {@link IECOConfigurableCellDrive} rather than {@code IECOConfigurableCellHost}, and does not yet have
 * the cell-workbench open hook - so the chest still implements {@link IECOCellWorkbenchDrive} for its
 * configuration contract, while the GUI button opens our own cell menu.</p>
 */
public class EnergizedMEChestBlockEntity extends AENetworkPowerBlockEntity
        implements IStorageProvider, ITerminalHost, IMEChest, IPriorityHost, ISaveProvider,
        ServerTickingBlockEntity, IECOCellWorkbenchDrive {
    public enum DisplayState implements StringRepresentable {
        OFF,
        ABSENT,
        EMPTY,
        PARTIAL,
        TYPES_FULL,
        FULL;

        @Override
        public String getSerializedName() {
            return name().toLowerCase();
        }
    }

    private static final double BASE_IDLE_POWER = 1.0;
    private static final double EC1_MAX_POWER = 200_000.0;
    private static final double ENERGIZED_MAX_POWER = 20_000_000.0;

    private final AppEngInternalInventory cellInventory = new AppEngInternalInventory(this, 1);
    private final IConfigManager config = new appeng.util.ConfigManager(this::saveChanges);

    private ItemStack cachedCellStack = ItemStack.EMPTY;
    private SupplierStorage cellStorage;
    private StorageCell currentCell;
    private boolean currentCellFromEco;
    private UUID cellInteractionId = UUID.randomUUID();
    private double idlePowerUsage = BASE_IDLE_POWER;
    private boolean gridNodeInitialized;
    private int priority;
    private DisplayState lastDisplayState = DisplayState.OFF;
    private boolean dropCellOnBreak = true;

    public EnergizedMEChestBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        double maxPower = state.is(ModRegistration.ENERGIZED_ME_CHEST_BLOCK.get())
                ? ENERGIZED_MAX_POWER : EC1_MAX_POWER;
        setInternalMaxPower(maxPower);
        setInternalPublicPowerStorage(true);
        setInternalPowerFlow(AccessRestriction.WRITE);
        setPowerSides(EnumSet.allOf(Direction.class));
        cellInventory.setMaxStackSize(0, 1);
        cellInventory.setFilter(new appeng.util.inv.filter.IAEItemFilter() {
            @Override
            public boolean allowInsert(InternalInventory inventory, int slot, ItemStack stack) {
                return acceptsCell(stack);
            }
        });
        config.registerSetting(Settings.SORT_BY, SortOrder.NAME);
        config.registerSetting(Settings.VIEW_MODE, ViewItems.ALL);
        config.registerSetting(Settings.SORT_DIRECTION, SortDir.ASCENDING);
        getMainNode().addService(IStorageProvider.class, this);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL);
        updateIdlePowerUsage(BASE_IDLE_POWER);
    }

    public static boolean isCellValid(ItemStack stack) {
        return isAe2Cell(stack) || isEcoCellAtOrBelow(stack, 0);
    }

    public boolean acceptsCell(ItemStack stack) {
        if (getBlockState().is(ModRegistration.ENERGIZED_ME_CHEST_BLOCK.get())) {
            return isAe2Cell(stack) || isEcoCellAtOrBelow(stack, 2)
                    || stack.is(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                            new ResourceLocation("neoecoae", "eco_infinite_item_cell")));
        }
        return isCellValid(stack);
    }

    private static boolean isAe2Cell(ItemStack stack) {
        return !stack.isEmpty() && StorageCells.isCellHandled(stack);
    }

    private static boolean isEcoCellAtOrBelow(ItemStack stack, int tier) {
        return !stack.isEmpty() && stack.getItem() instanceof IECOStorageCellItem cell
                && cell.getTier().getTier() <= tier;
    }

    @Override
    public InternalInventory getInternalInventory() {
        return cellInventory;
    }

    public AppEngInternalInventory getCellSlotInventory() {
        return cellInventory;
    }

    public ItemStack getCell() {
        return cellInventory.getStackInSlot(0);
    }

    public StorageCell getCurrentCell() {
        updateHandler();
        return currentCell;
    }

    @Override
    public IECOStorageCell getCellInventory() {
        updateHandler();
        return currentCellFromEco && currentCell instanceof IECOStorageCell ecoCell ? ecoCell : null;
    }

    /** Present for parity with 1.21.1's workbench drive contract; eco 20.5.11 does not call it. */
    public BlockEntity getCellWorkbenchBlockEntity() {
        return this;
    }

    public boolean isFormed() {
        return !isRemoved();
    }

    public boolean canPlayerInteract(Player player) {
        return !isRemoved() && player.level() == level;
    }

    public List<? extends IECOCellWorkbenchDrive> getStorageDrivesForIntegration() {
        return List.of(this);
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition.immutable();
    }

    @Override
    public UUID getCellInteractionId() {
        return cellInteractionId;
    }

    @Override
    public boolean canExtractCell() {
        return !isRemoved();
    }

    @Override
    public int getConfiguredCellPriority() {
        return priority;
    }

    @Override
    public void setConfiguredCellPriority(int priority) {
        setPriority(priority);
    }

    @Nullable
    @Override
    public ItemStack getCellStack() {
        ItemStack stack = getCell();
        return stack.isEmpty() ? null : stack;
    }

    @Override
    public void setCellStack(ItemStack stack) {
        if (!canExtractCell()) {
            return;
        }
        if (stack == null) {
            if (getCell().isEmpty()) {
                return;
            }
        } else if (!acceptsCell(stack) || stack.getCount() != 1) {
            return;
        }

        releaseCurrentCell();
        cachedCellStack = ItemStack.EMPTY;
        currentCell = null;
        currentCellFromEco = false;
        cellInteractionId = UUID.randomUUID();
        cellInventory.setItemDirect(0, stack == null ? ItemStack.EMPTY : stack);
        idlePowerUsage = BASE_IDLE_POWER;
        updateIdlePowerUsage(BASE_IDLE_POWER);
        updateHandler();
        IStorageProvider.requestUpdate(getMainNode());
        markForUpdate();
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return acceptsCell(stack);
    }

    @Override
    public void reloadCellConfiguration() {
        if (level == null || level.isClientSide || getCell().isEmpty()) {
            return;
        }
        releaseCurrentCell();
        cachedCellStack = ItemStack.EMPTY;
        currentCell = null;
        currentCellFromEco = false;
        updateHandler();
        IStorageProvider.requestUpdate(getMainNode());
        markForUpdate();
    }

    public DisplayState getDisplayState() {
        if (isClientSide()) {
            return getBlockState().getValue(EnergizedMEChestBlock.CELL_STATE);
        }
        if (!isPowered()) {
            return DisplayState.OFF;
        }
        return displayStateOf(getCellStatus());
    }

    public CellState getCellStatus() {
        StorageCell cell = getCurrentCell();
        return cell == null ? CellState.ABSENT : cell.getStatus();
    }

    // AE2's MEStorageMenu hands IMEChest hosts its own buffer as the power source instead of
    // building a ChannelPowerSrc from getActionableNode().getGrid(). That matters when a chest is
    // placed without an adjacent AE2 network: with only ITerminalHost, the menu constructor would
    // dereference a null grid on the first click and no GUI would appear at all.
    @Override
    public int getCellCount() {
        return getCell().isEmpty() ? 0 : 1;
    }

    @Override
    public CellState getCellStatus(int slot) {
        return slot == 0 ? getCellStatus() : CellState.ABSENT;
    }

    @Override
    public boolean isCellBlinking(int slot) {
        return false;
    }

    @Override
    public Item getCellItem(int slot) {
        return slot == 0 ? getCell().getItem() : Items.AIR;
    }

    @Override
    public MEStorage getCellInventory(int slot) {
        return slot == 0 ? getCurrentCell() : null;
    }

    @Override
    public StorageCell getOriginalCellInventory(int slot) {
        return slot == 0 ? getCurrentCell() : null;
    }

    private static DisplayState displayStateOf(CellState status) {
        return switch (status) {
            case ABSENT -> DisplayState.ABSENT;
            case EMPTY -> DisplayState.EMPTY;
            case NOT_EMPTY -> DisplayState.PARTIAL;
            case TYPES_FULL -> DisplayState.TYPES_FULL;
            case FULL -> DisplayState.FULL;
        };
    }

    public boolean isPowered() {
        if (isClientSide()) {
            return getBlockState().getValue(EnergizedMEChestBlock.CELL_STATE) != DisplayState.OFF;
        }
        return getMainNode().isPowered() || getAECurrentPower() > 0.0;
    }

    public boolean openTerminal(Player player) {
        if (getCurrentCell() == null) {
            player.displayClientMessage(Component.translatable(
                    "message.neoecoprototype1201.energized_me_chest.no_cell"), true);
            // A top click on an empty chest still opens the single-cell slot menu so the player can
            // insert a storage cell from the same face, instead of getting a dead click.
            openCellMenu(player);
            return false;
        }
        // 1.20.1's chest terminal is MEStorageMenu on an ITerminalHost/IMEChest; it reads
        // getInventory() below, so both AE2 cells and eco cells open their own content rather
        // than the whole grid.
        boolean opened = MenuOpener.open(MEStorageMenu.TYPE, player, MenuLocators.forBlockEntity(this));
        if (!opened) {
            appeng.core.AELog.warn("Could not open ME chest terminal at %s", getBlockPos());
        }
        return opened;
    }

    public void openCellMenu(Player player) {
        boolean opened = MenuOpener.open(
                Registration.ENERGIZED_ME_CHEST_MENU.get(), player, MenuLocators.forBlockEntity(this));
        if (!opened) {
            appeng.core.AELog.warn("Could not open ME chest cell menu at %s", getBlockPos());
        }
    }

    @Override
    public MEStorage getInventory() {
        // MEStorageMenu.tick() compares storage != host.getInventory() by reference and calls
        // setValidMenu(false) on a mismatch. Returning a fresh SupplierStorage each call would
        // therefore close the terminal on the very first tick after opening it.
        if (cellStorage == null) {
            cellStorage = new SupplierStorage(this::getCurrentCell);
        }
        return cellStorage;
    }

    @Override
    public void mountInventories(IStorageMounts mounts) {
        if (!getMainNode().isOnline()) {
            return;
        }
        StorageCell cell = getCurrentCell();
        if (cell != null) {
            mounts.mount(cell, priority);
        }
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public void setPriority(int priority) {
        if (this.priority != priority) {
            this.priority = priority;
            IStorageProvider.requestUpdate(getMainNode());
            saveChanges();
        }
    }

    @Override
    public IConfigManager getConfigManager() {
        return config;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return UpgradeInventories.empty();
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return (getBlockState().is(ModRegistration.EC1_ME_CHEST_BLOCK.get())
                ? ModRegistration.EC1_ME_CHEST_BLOCK.get()
                : ModRegistration.ENERGIZED_ME_CHEST_BLOCK.get()).asItem().getDefaultInstance();
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.open(Registration.ENERGIZED_ME_CHEST_MENU.get(), player, MenuLocators.forBlockEntity(this));
    }

    private void updateIdlePowerUsage(double usage) {
        idlePowerUsage = usage;
        if (!gridNodeInitialized || getMainNode().isReady()) {
            getMainNode().setIdlePowerUsage(usage);
        }
    }

    @Override
    public void serverTick() {
        IGrid grid = getMainNode().getGrid();
        if (grid == null || !grid.getEnergyService().isNetworkPowered()) {
            super.extractAEPower(idlePowerUsage * PowerMultiplier.CONFIG.multiply(1.0), Actionable.MODULATE);
        }
        updateDisplay();
    }

    @Override
    protected void emitPowerStateEvent(GridPowerStorageStateChanged.PowerEventType eventType) {
        getMainNode().ifPresent(grid -> grid.postEvent(new GridPowerStorageStateChanged(this, eventType)));
        updateDisplay();
        markForUpdate();
    }

    @Override
    public void onChangeInventory(InternalInventory inventory, int slot) {
        if (inventory != cellInventory) {
            return;
        }
        releaseCurrentCell();
        cachedCellStack = ItemStack.EMPTY;
        currentCell = null;
        currentCellFromEco = false;
        cellInteractionId = UUID.randomUUID();
        idlePowerUsage = BASE_IDLE_POWER;
        updateIdlePowerUsage(BASE_IDLE_POWER);
        updateHandler();
        IStorageProvider.requestUpdate(getMainNode());
        markForUpdate();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State state) {
        super.onMainNodeStateChanged(state);
        IStorageProvider.requestUpdate(getMainNode());
        updateDisplay();
    }

    @Override
    public void saveChanges() {
        if (currentCell != null) {
            currentCell.persist();
        }
        super.saveChanges();
    }

    @Override
    protected void writeToStream(FriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeVarInt(net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(getCell().getItem()));
    }

    @Override
    protected boolean readFromStream(FriendlyByteBuf data) {
        boolean changed = super.readFromStream(data);
        Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(data.readVarInt());
        ItemStack stack = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        if (getCell().getItem() != item) {
            cellInventory.setItemDirect(0, stack);
            changed = true;
        }
        return changed;
    }

    @Override
    public void saveAdditional(CompoundTag data) {
        super.saveAdditional(data);
        cellInventory.writeToNBT(data, "cell");
        config.writeToNBT(data);
        data.putInt("priority", priority);
    }

    @Override
    public void loadTag(CompoundTag data) {
        super.loadTag(data);
        releaseCurrentCell();
        cachedCellStack = ItemStack.EMPTY;
        currentCell = null;
        currentCellFromEco = false;
        cellInteractionId = UUID.randomUUID();
        cellInventory.readFromNBT(data, "cell");
        config.readFromNBT(data);
        priority = data.getInt("priority");
        updateHandler();
    }

    @Override
    public void onReady() {
        super.onReady();
        gridNodeInitialized = true;
        updateHandler();
        IStorageProvider.requestUpdate(getMainNode());
        updateDisplay();
    }

    @Override
    public void onChunkUnloaded() {
        releaseCurrentCell();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        releaseCurrentCell();
        super.setRemoved();
    }

    public void preparePlayerBreak(boolean creative) {
        dropCellOnBreak = !creative;
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        ItemStack cell = getCell();
        if (!cell.isEmpty()) {
            releaseCurrentCell();
            cellInventory.setItemDirect(0, ItemStack.EMPTY);
            cachedCellStack = ItemStack.EMPTY;
            currentCell = null;
            currentCellFromEco = false;
            cellInteractionId = UUID.randomUUID();
            idlePowerUsage = BASE_IDLE_POWER;
            updateIdlePowerUsage(BASE_IDLE_POWER);
            IStorageProvider.requestUpdate(getMainNode());
        }
        super.addAdditionalDrops(level, pos, drops);
        if (!cell.isEmpty() && dropCellOnBreak) {
            drops.add(cell);
        }
    }

    private void updateHandler() {
        if (isClientSide()) {
            return;
        }
        ItemStack stack = getCell();
        if (stack.isEmpty()) {
            releaseCurrentCell();
            cachedCellStack = stack;
            idlePowerUsage = BASE_IDLE_POWER;
            updateIdlePowerUsage(BASE_IDLE_POWER);
            return;
        }
        if (cachedCellStack == stack && currentCell != null) {
            return;
        }

        releaseCurrentCell();
        cachedCellStack = stack;
        StorageCell cell = null;
        boolean fromEco = false;
        if (StorageCells.isCellHandled(stack)) {
            cell = StorageCells.getCellInventory(stack, this);
        }
        if (cell == null && ECOStorageCells.isCellHandled(stack)) {
            cell = ECOStorageCells.getCellInventory(stack, this);
            fromEco = cell != null;
        }
        currentCell = cell;
        currentCellFromEco = fromEco;
        idlePowerUsage = BASE_IDLE_POWER + (cell == null ? 0.0 : cell.getIdleDrain());
        updateIdlePowerUsage(idlePowerUsage);
        updateDisplay();
    }

    private void releaseCurrentCell() {
        if (currentCell != null) {
            currentCell.persist();
            if (currentCellFromEco && !cachedCellStack.isEmpty()) {
                ECOStorageCells.releaseCellInventory(cachedCellStack, this);
            }
        }
        currentCell = null;
        currentCellFromEco = false;
    }

    private void updateDisplay() {
        if (isClientSide()) {
            return;
        }
        CellState status = currentCell == null ? CellState.ABSENT : currentCell.getStatus();
        DisplayState state = isPowered() ? displayStateOf(status) : DisplayState.OFF;
        if (state != lastDisplayState) {
            lastDisplayState = state;
            markForUpdate();
        }
    }
}
