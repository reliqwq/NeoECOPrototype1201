package cn.dancingsnow.neoecoprototype1201.blockentity.crafting;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.IPowerChannelState;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkInvBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.CombinedInternalInventory;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig;
import cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipe;
import cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipes;
import cn.dancingsnow.neoecoprototype1201.registration.ModRegistration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

/**
 * Standalone processor assembler, following the 1.21.1 line's shape: {@code AENetworkInvBlockEntity +
 * IUpgradeableObject + IGridTickable + ICraftingMachine + IPowerChannelState}. It does not inherit AE2's
 * {@code MolecularAssemblerBlockEntity}, so AE2's one-item-per-slot crafting grid, its item-only completion
 * path and its encoded-pattern slot are all absent. Instead this block owns a nine-slot 64-stack input grid
 * that the player fills by hand, and a single output slot for whatever the AE2 network refuses.
 *
 * <p>Both the hand-fed path and the pattern-provider path run through {@link SimplifyAssemblerJob}: a batch
 * takes the largest integral number of complete sets available (capped at four for L1, or the server config
 * for EC9), consumes the inputs up front, and delivers the result into the AE2 network first. In-flight
 * progress is not persisted; surviving grid contents restart a batch on load, matching 1.21.1.
 */
public class SimplifyStonecuttingAssemblerBlockEntity extends AENetworkInvBlockEntity
        implements IUpgradeableObject, IGridTickable, ICraftingMachine, IPowerChannelState {
    public static final ResourceLocation OUTPUT_INVENTORY =
            new ResourceLocation(Prototype1201.MOD_ID, "assembler_output");
    public static final ResourceLocation PREVIEW_INVENTORY =
            new ResourceLocation(Prototype1201.MOD_ID, "assembler_preview");

    /** Named, because a refusal is the reading a player reports and a stack trace is not. */
    private static final Logger LOGGER = LoggerFactory.getLogger("neoeco1201-assembler");

    private static final int GRID_SLOTS = 9;
    private static final int LEGACY_UPGRADE_SLOTS = 5;
    private static final int EC9_UPGRADE_SLOTS = 6;
    /** Same manual-batch ceiling as the 1.21.1 line's basic assembler. */
    private static final int L1_MAX_RUNS_PER_CYCLE = 4;
    /** Progress per tick and its energy tax for zero through six speed cards - AE2's own assembler curve. */
    private static final int[] SPEED_RATE = {10, 13, 17, 20, 25, 50, 100};
    private static final double[] SPEED_TAX = {1.0, 1.3, 1.7, 2.0, 2.5, 5.0, 10.0};
    /** The L1 cycle is three times as long as the EC9's, as on the 1.21.1 line. */
    private static final double L1_PROGRESS_FACTOR = 1.0D / 3.0D;
    /** The pigmee machine runs exactly one set per cycle and nothing more. */
    public static final int PIGMEE_MAX_RUNS_PER_CYCLE = 1;
    /**
     * The pigmee machine takes no speed cards at all: its GUI carries no upgrade column (AE2 widens the
     * window for one and our 176-wide background has no strip there, which showed the panel floating on
     * the world), so the cycle is a flat 30 s = {@value #PIGMEE_CYCLE_TICKS} ticks.
     */
    static final int PIGMEE_CYCLE_TICKS = 30 * 20;
    /** The pigmee machine draws a flat 10 AE per running tick, the base of AE2's own curve. */
    static final double PIGMEE_POWER_PER_TICK = 10.0;

    /** Progress units per tick for a pigmee cycle: 100 spread over the flat 600-tick clock. */
    static double pigmeeProgressPerTick() {
        return 100.0 / PIGMEE_CYCLE_TICKS;
    }

    /** Which half of the split recipe family this machine answers. */
    public enum Family {
        L1, EC9, PIGMEE
    }

    /** Which flavour of the shared machine this instance is; the screen picks its style by it. */
    public Family getFamily() {
        return family;
    }

    private final AppEngInternalInventory previewInventory = new AppEngInternalInventory(this, GRID_SLOTS);
    private final AppEngInternalInventory outputInventory = new AppEngInternalInventory(this, 1);
    private final CombinedInternalInventory internalInventory =
            new CombinedInternalInventory(previewInventory, outputInventory);
    private final IUpgradeInventory upgrades;
    private final Family family;

    @Nullable
    private SimplifyAssemblerJob activeJob;
    @Nullable
    private ProcessorAssemblerRecipe manualRecipe;
    private long manualRuns;
    private double progress;
    private boolean isAwake;
    private boolean powered;
    /** Guards against the grid's own onChangeInventory re-entering tryStartManualJob while we shrink slots. */
    private boolean manualBusy;
    /** Last reason a non-empty grid failed to start, so a blocked machine logs once per cause. */
    @Nullable
    private String lastManualBlocked;
    /** Stream-synced animation inputs for the block's crafting renderer, matching the 1.21.1 line. */
    private byte animationSpeed;
    private ItemStack animationDisplay = ItemStack.EMPTY;
    /** The last pattern output we logged a refusal for, so a provider retrying every tick logs once. */
    @Nullable
    private AEItemKey refusedOutput;

    public SimplifyStonecuttingAssemblerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        this(type, pos, state, Family.L1);
    }

    public SimplifyStonecuttingAssemblerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                                    Family family) {
        super(type, pos, state);
        this.family = family;
        var machineItem = family == Family.EC9
                ? ModRegistration.EC9_PROCESSOR_ASSEMBLER_BLOCK.get()
                : family == Family.PIGMEE
                        ? ModRegistration.PIGMEE_ASSEMBLER_BLOCK.get()
                        : ModRegistration.SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK.get();
        // The pigmee machine accepts no upgrades at all: an empty inventory registers no UPGRADE slots,
        // so its GUI shows no upgrade column and no card can ever go in.
        this.upgrades = family == Family.PIGMEE
                ? UpgradeInventories.empty()
                : UpgradeInventories.forMachine(machineItem,
                        family == Family.EC9 ? EC9_UPGRADE_SLOTS : LEGACY_UPGRADE_SLOTS, this::saveChanges);
        getMainNode().setVisualRepresentation(machineItem)
                .setIdlePowerUsage(10.0)
                .addService(IGridTickable.class, this);
    }

    // ---------------------------------------------------------------- inventory plumbing

    @Override
    public InternalInventory getInternalInventory() {
        return internalInventory;
    }

    @Override
    public InternalInventory getSubInventory(ResourceLocation id) {
        if (appeng.api.inventories.ISegmentedInventory.UPGRADES.equals(id)) {
            return upgrades;
        }
        if (OUTPUT_INVENTORY.equals(id)) {
            return outputInventory;
        }
        if (PREVIEW_INVENTORY.equals(id)) {
            return previewInventory;
        }
        return super.getSubInventory(id);
    }

    @Override
    protected InternalInventory getExposedInventoryForSide(Direction side) {
        return previewInventory;
    }

    @Override
    public AECableType getCableConnectionType(Direction side) {
        return AECableType.COVERED;
    }

    /** The nine writable slots shown in the assembler's 3x3 grid, with full stack limits. */
    public InternalInventory getManualGrid() {
        return previewInventory;
    }

    public InternalInventory getOutputInventory() {
        return outputInventory;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    @Override
    public void onChangeInventory(InternalInventory inv, int slot) {
        saveChanges();
        if (inv == previewInventory && level != null && !level.isClientSide && !manualBusy) {
            tryStartManualJob();
        }
        updateSleepiness();
    }

    public int getCraftingProgress() {
        return (int) progress;
    }

    /** The result shown in the output slot while a cycle is in flight. */
    public ItemStack getAnimationDisplay() {
        return animationDisplay;
    }

    /** Speed-card curve value driving the block's crafting animation interval. */
    public byte getAnimationSpeed() {
        return animationSpeed;
    }

    /** The pattern this machine is currently running, or null for a hand-fed batch. */
    @Nullable
    public IPatternDetails getCurrentPattern() {
        return activeJob == null ? null : activeJob.pattern();
    }

    private void updateSleepiness() {
        boolean wantsWork = activeJob != null || !previewInventory.isEmpty() || !outputInventory.isEmpty();
        if (isAwake != wantsWork) {
            isAwake = wantsWork;
            getMainNode().ifPresent((grid, node) -> {
                if (isAwake) {
                    grid.getTickManager().wakeDevice(node);
                } else {
                    grid.getTickManager().sleepDevice(node);
                }
            });
        }
    }

    // ---------------------------------------------------------------- cycles

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        boolean gridBusy = activeJob != null;
        if (!gridBusy && level != null && !level.isClientSide) {
            for (int slot = 0; slot < GRID_SLOTS; slot++) {
                if (!previewInventory.getStackInSlot(slot).isEmpty()) {
                    gridBusy = true;
                    break;
                }
            }
        }
        return gridBusy ? new TickingRequest(1, 1, false, false)
                : new TickingRequest(1, 1, !isAwake, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        return tickManual(ticksSinceLastCall);
    }

    private TickRateModulation tickManual(int ticksSinceLastCall) {
        if (level == null || level.isClientSide) {
            return TickRateModulation.SLEEP;
        }
        ejectManualOutputToNetwork();
        if (activeJob == null) {
            // onChangeInventory is the normal trigger; this covers a grid filled through an external inventory.
            tryStartManualJob();
        }
        if (activeJob == null) {
            updateSleepiness();
            return isAwake ? TickRateModulation.FASTER : TickRateModulation.SLEEP;
        }
        // Never finish into an occupied output slot; a second result would overwrite the first.
        if (!outputInventory.getStackInSlot(0).isEmpty()) {
            updateSleepiness();
            return TickRateModulation.FASTER;
        }
        int cards = Math.min(upgrades.getInstalledUpgrades(AEItems.SPEED_CARD), SPEED_RATE.length - 1);
        int rate = SPEED_RATE[cards];
        double tax = SPEED_TAX[cards];
        IGrid grid = getMainNode().getGrid();
        IEnergyService energy = grid == null ? null : grid.getEnergyService();
        double drawn = energy == null ? 0 : energy.extractAEPower(
                (double) ticksSinceLastCall * rate * tax, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (family == Family.PIGMEE) {
            // The pigmee machine keeps AE2's base 10 AE/tick draw but stretches one run over its own
            // slower clock: a flat 30 s (600 ticks), no speed cards. The extracted AE counts powered
            // ticks, so a power-starved grid earns proportionally fewer ticks just like the families.
            int poweredTicks = (int) (drawn / PIGMEE_POWER_PER_TICK);
            progress += poweredTicks * pigmeeProgressPerTick();
        } else {
            progress += (drawn / tax) * (family == Family.L1 ? L1_PROGRESS_FACTOR : 1.0D);
        }
        if (progress >= 100) {
            completeJob();
        }
        updateSleepiness();
        return isAwake ? TickRateModulation.FASTER : TickRateModulation.SLEEP;
    }

    private void completeJob() {
        SimplifyAssemblerJob job = activeJob;
        activeJob = null;
        progress = 0;
        if (job == null || level == null || level.isClientSide) {
            manualRecipe = null;
            manualRuns = 0;
            animationSpeed = 0;
            animationDisplay = ItemStack.EMPTY;
            return;
        }
        ProcessorAssemblerRecipe recipe = job.recipe();
        if (recipe.hasItemOutput()) {
            long remaining = (long) recipe.output().getCount() * job.runs();
            int maxStack = recipe.output().getMaxStackSize();
            // Hand-fed output goes straight back to the AE2 network; only what the network refuses
            // tries the neighbouring containers, and whatever still remains waits in the output slot.
            while (remaining > 0) {
                int count = (int) Math.min(maxStack, remaining);
                remaining -= count;
                ItemStack batch = recipe.output();
                batch.setCount(count);
                ItemStack rest = batch.copy();
                rest.shrink((int) Math.min(count, insertIntoNetwork(batch)));
                if (!rest.isEmpty()) {
                    for (Direction direction : Direction.values()) {
                        var neighbor = InternalInventory.wrapExternal(
                                level, worldPosition.relative(direction), direction.getOpposite());
                        if (neighbor == null) {
                            continue;
                        }
                        rest = neighbor.addItems(rest);
                        if (rest.isEmpty()) {
                            break;
                        }
                    }
                }
                if (!rest.isEmpty() && outputInventory.getStackInSlot(0).isEmpty()) {
                    outputInventory.setItemDirect(0, rest);
                    rest = ItemStack.EMPTY;
                }
                if (!rest.isEmpty()) {
                    AEItemKey key = AEItemKey.of(rest);
                    if (key != null) {
                        deliverSurplus(key, rest.getCount());
                    }
                }
            }
        }
        boolean handFed = job.pattern() == null;
        manualRecipe = null;
        manualRuns = 0;
        animationSpeed = 0;
        animationDisplay = ItemStack.EMPTY;
        lastManualBlocked = null;
        saveChanges();
        markForUpdate();
        if (handFed) {
            tryStartManualJob();
        }
    }

    // ---------------------------------------------------------------- hand-fed input

    /**
     * Hand-fed cycle: the player fills the nine-slot grid, and the machine matches its contents against a
     * recipe and starts on its own - no AE2 pattern, no crafting job. As on the 1.21.1 line, one batch takes
     * the largest integral number of complete sets available in the occupied slots (capped at four for L1
     * and {@code processor_assembler_max_runs_per_cycle} for EC9) and produces that many results in one go.
     * The remainder stays in the grid for the next batch; a full output slot stops the next cycle.
     */
    private void tryStartManualJob() {
        if (level == null || level.isClientSide || manualBusy) {
            return;
        }
        ItemStack[] held = new ItemStack[GRID_SLOTS];
        boolean hasGrid = false;
        for (int slot = 0; slot < GRID_SLOTS; slot++) {
            held[slot] = previewInventory.getStackInSlot(slot);
            hasGrid |= !held[slot].isEmpty();
        }
        if (!hasGrid) {
            lastManualBlocked = null;
            return;
        }
        String blocked = null;
        // A network pattern owns the machine while its cycle is running; never hijack its materials.
        if (manualRecipe != null) {
            blocked = "a hand-fed job is already running";
        } else if (getCurrentPattern() != null) {
            blocked = "AE2 pattern plan is active";
        } else if (!outputInventory.getStackInSlot(0).isEmpty()) {
            blocked = "output slot is occupied";
        }
        ProcessorAssemblerRecipe recipe = null;
        if (blocked == null) {
            recipe = ProcessorAssemblerRecipes.resolveByInputs(
                    level, held, family == Family.EC9);
            if (recipe == null) {
                blocked = "no declared or derived recipe matches " + describeGrid(held);
            }
        }
        if (blocked != null) {
            if (!blocked.equals(lastManualBlocked)) {
                lastManualBlocked = blocked;
                LOGGER.warn("[stonecutting assembler] manual job blocked at {}: {}；grid={}",
                        worldPosition, blocked, describeGrid(held));
            }
            return;
        }
        lastManualBlocked = null;
        manualBusy = true;
        try {
            long cap = family == Family.EC9
                    ? NeoECOPrototypeServerConfig.processorAssemblerMaxRunsPerCycle()
                    : family == Family.PIGMEE ? PIGMEE_MAX_RUNS_PER_CYCLE : L1_MAX_RUNS_PER_CYCLE;
            long runs = cap;
            for (ItemStack stack : held) {
                if (!stack.isEmpty()) {
                    runs = Math.min(runs, stack.getCount());
                }
            }
            if (runs <= 0) {
                return;
            }
            for (int slot = 0; slot < GRID_SLOTS; slot++) {
                if (!held[slot].isEmpty()) {
                    ItemStack left = held[slot].copy();
                    left.shrink((int) runs);
                    previewInventory.setItemDirect(slot, left);
                }
            }
            activeJob = new SimplifyAssemblerJob(null, recipe, runs);
            manualRecipe = recipe;
            manualRuns = runs;
            progress = 0;
            int cards = Math.min(upgrades.getInstalledUpgrades(AEItems.SPEED_CARD), SPEED_RATE.length - 1);
            animationSpeed = (byte) SPEED_RATE[cards];
            animationDisplay = recipe.output();
            LOGGER.info("[stonecutting assembler] started manual job at {}: {} x {} (speedCards={}, rate={})",
                    worldPosition, recipe.getId(), runs, cards, SPEED_RATE[cards]);
            saveChanges();
            markForUpdate();
            updateSleepiness();
            getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
        } finally {
            manualBusy = false;
        }
    }

    /** Names every occupied grid slot once, for the blocked-job warning. */
    private static String describeGrid(ItemStack[] held) {
        var parts = new java.util.ArrayList<String>();
        for (int slot = 0; slot < held.length; slot++) {
            if (!held[slot].isEmpty()) {
                parts.add(slot + "=" + net.minecraftforge.registries.ForgeRegistries.ITEMS
                        .getKey(held[slot].getItem()) + "x" + held[slot].getCount());
            }
        }
        return String.join(", ", parts);
    }

    // ---------------------------------------------------------------- pattern intake

    @Override
    public boolean acceptsPlans() {
        return activeJob == null;
    }

    @Override
    public boolean isPowered() {
        return powered;
    }

    @Override
    public boolean isActive() {
        return powered;
    }

    /** The name this machine answers with: its own block's, or the player's rename. */
    public Component getMachineTitle() {
        return hasCustomName() ? getCustomName() : getBlockState().getBlock().getName();
    }

    @Override
    public PatternContainerGroup getCraftingMachineInfo() {
        int cards = upgrades.getInstalledUpgrades(AEItems.SPEED_CARD);
        List<Component> tooltip = cards > 0
                ? List.of(Component.translatable("gui.tooltips.ae2.CpuStatusCoProcessors", cards))
                : List.of();
        return new PatternContainerGroup(
                AEItemKey.of(getBlockState().getBlock()),
                getMachineTitle(),
                tooltip);
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs, Direction direction) {
        if (level == null || level.isClientSide || activeJob != null) {
            return false;
        }
        ProcessorAssemblerRecipe recipe = matchRecipe(pattern);
        if (recipe == null) {
            logRefusal(pattern, "这台机器只跑处理器装配配方，普通分子装配样板请交给分子装配室");
            return false;
        }
        long runs = SimplifyAssemblerJob.requestedRuns(pattern, recipe);
        int runCap = family == Family.EC9
                ? NeoECOPrototypeServerConfig.processorAssemblerMaxRunsPerCycle()
                : family == Family.PIGMEE ? PIGMEE_MAX_RUNS_PER_CYCLE : L1_MAX_RUNS_PER_CYCLE;
        if (runs <= 0 || runs > runCap) {
            logRefusal(pattern, family == Family.EC9
                    ? "样板请求 " + runs + " 份，超过 processor_assembler_max_runs_per_cycle=" + runCap
                    : "L1 一次最多执行 " + runCap + " 份，拒绝请求 " + runs + " 份的样板");
            return false;
        }
        if (!SimplifyAssemblerJob.consumeJobInputs(pattern, inputs)) {
            logRefusal(pattern, "网络原料不足，或者这一批原料的配方不匹配");
            return false;
        }
        refusedOutput = null;
        activeJob = new SimplifyAssemblerJob(pattern, recipe, runs);
        progress = 0;
        int cards = Math.min(upgrades.getInstalledUpgrades(AEItems.SPEED_CARD), SPEED_RATE.length - 1);
        animationSpeed = (byte) SPEED_RATE[cards];
        animationDisplay = recipe.hasItemOutput() ? recipe.output() : ItemStack.EMPTY;
        markForUpdate();
        saveChanges();
        updateSleepiness();
        return true;
    }

    @Nullable
    private ProcessorAssemblerRecipe matchRecipe(IPatternDetails pattern) {
        return ProcessorAssemblerRecipes.resolve(level, pattern, family == Family.EC9);
    }

    // ---------------------------------------------------------------- outputs

    /** Offer a finished stack to the AE2 network first; returns how many items were accepted. */
    private long insertIntoNetwork(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        IGrid network = getMainNode().getGrid();
        AEItemKey key = AEItemKey.of(stack);
        if (network == null || key == null) {
            return 0;
        }
        return network.getStorageService().getInventory().insert(
                key, stack.getCount(), Actionable.MODULATE, IActionSource.ofMachine(this));
    }

    /** Drain any output slot leftovers back into the network once storage has room again. */
    private void ejectManualOutputToNetwork() {
        ItemStack waiting = outputInventory.getStackInSlot(0);
        if (waiting.isEmpty()) {
            return;
        }
        long accepted = insertIntoNetwork(waiting);
        if (accepted <= 0) {
            return;
        }
        manualBusy = true;
        try {
            ItemStack left = waiting.copy();
            left.shrink((int) Math.min(left.getCount(), accepted));
            outputInventory.setItemDirect(0, left);
            saveChanges();
        } finally {
            manualBusy = false;
        }
    }

    /**
     * Where the part of a finished cycle that did not fit into the one ejected stack goes: this grid's
     * storage, since a cycle can only hand over a single stack of an item. Whatever the network will not
     * take falls next to the machine - the alternative is that the materials simply stop existing.
     */
    private void deliverSurplus(AEItemKey what, long amount) {
        long left = amount;
        var grid = getMainNode().getGrid();
        if (grid != null) {
            left -= grid.getStorageService().getInventory().insert(what, left,
                    Actionable.MODULATE, IActionSource.ofMachine(this));
        }
        if (left <= 0) {
            return;
        }
        if (!(getLevel() instanceof ServerLevel serverLevel)) {
            LOGGER.warn("[stonecutting assembler] had no output for {} x {} at {}",
                    what, left, worldPosition);
            return;
        }
        var center = worldPosition.getCenter();
        int stackSize = what.toStack(1).getMaxStackSize();
        while (left > 0) {
            int count = (int) Math.min(stackSize, left);
            serverLevel.addFreshEntity(new ItemEntity(serverLevel, center.x, center.y, center.z,
                    new ItemStack(what.getItem(), count)));
            left -= count;
        }
    }

    /**
     * Refusing silently is what made this impossible to diagnose from a report: the crafting CPU had
     * already accepted the job, so all the player sees is materials that never move. Logged once per
     * machine per output, because a provider retries a refused pattern every tick.
     */
    private void logRefusal(IPatternDetails pattern, String reason) {
        GenericStack[] outputs = pattern.getOutputs();
        AEItemKey output = outputs.length == 1 && outputs[0].what() instanceof AEItemKey key ? key : null;
        if (output == null || output.equals(refusedOutput)) {
            return;
        }
        refusedOutput = output;
        StringBuilder slots = new StringBuilder();
        for (IPatternDetails.IInput slot : pattern.getInputs()) {
            GenericStack[] possible = slot.getPossibleInputs();
            slots.append('[').append(possible.length).append('x')
                    .append(possible.length > 0 ? possible[0].amount() : 0).append('x')
                    .append(slot.getMultiplier()).append(']');
        }
        LOGGER.warn("[stonecutting assembler] refused a pattern at {}: {}；outputs={} "
                        + "patternClass={} slots={} askedBy={} (每槽 = 候选数 x 每候选数量 x 批量倍数)",
                worldPosition, reason, Arrays.toString(outputs),
                pattern.getClass().getSimpleName(), slots, describeCallers());
    }

    /** The first few callers outside our own code, so a refusal says who pushed. */
    private String describeCallers() {
        var picked = new java.util.ArrayList<String>();
        for (var frame : Thread.currentThread().getStackTrace()) {
            String cls = frame.getClassName();
            if (cls.startsWith("java.") || cls.startsWith("jdk.")
                    || cls.startsWith("cn.dancingsnow.neoecoprototype1201.")) {
                continue;
            }
            picked.add(cls.substring(cls.lastIndexOf('.') + 1) + "#" + frame.getMethodName());
            if (picked.size() == 4) {
                break;
            }
        }
        return picked.isEmpty() ? "unknown" : String.join(" < ", picked);
    }

    // ---------------------------------------------------------------- client sync

    /** Matches AE2's own assembler: the power light tracks grid energy, not just channel state. */
    @Override
    public void onMainNodeStateChanged(appeng.api.networking.IGridNodeListener.State state) {
        if (state == appeng.api.networking.IGridNodeListener.State.GRID_BOOT) {
            return;
        }
        boolean nowPowered = false;
        IGrid grid = getMainNode().getGrid();
        if (grid != null && getMainNode().isPowered()) {
            nowPowered = grid.getEnergyService()
                    .extractAEPower(1.0, Actionable.SIMULATE, PowerMultiplier.CONFIG) > 1.0E-4;
        }
        if (nowPowered != powered) {
            powered = nowPowered;
            markForUpdate();
        }
    }

    @Override
    protected boolean readFromStream(FriendlyByteBuf buf) {
        boolean changed = super.readFromStream(buf);
        byte speed = buf.readByte();
        ItemStack display = buf.readItem();
        boolean nowPowered = buf.readBoolean();
        changed |= speed != animationSpeed || !ItemStack.matches(display, animationDisplay)
                || nowPowered != powered;
        animationSpeed = speed;
        animationDisplay = display;
        powered = nowPowered;
        return changed;
    }

    @Override
    protected void writeToStream(FriendlyByteBuf buf) {
        super.writeToStream(buf);
        buf.writeByte(animationSpeed);
        buf.writeItem(animationDisplay);
        buf.writeBoolean(powered);
    }

    // ---------------------------------------------------------------- persistence and drops

    // No getUpdateTag() override: AEBaseBlockEntity.load() takes its fast #upd-only path only when
    // tag.size() == 1. Adding any extra key (the old manualDisplay) forced the full loadTag() path
    // on the client, which cleared the nine-slot grid and made hand-fed items flash out and back in
    // on every markForUpdate(). animationDisplay now travels in writeToStream() instead.

    @Override
    public void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        previewInventory.writeToNBT(tag, "manualGrid");
        outputInventory.writeToNBT(tag, "outputInventory");
        upgrades.writeToNBT(tag, "upgrades");
    }

    @Override
    public void loadTag(CompoundTag tag) {
        super.loadTag(tag);
        if (tag.contains("manualGrid")) {
            manualBusy = true;
            try {
                previewInventory.clear();
                previewInventory.readFromNBT(tag, "manualGrid");
                outputInventory.clear();
                outputInventory.readFromNBT(tag, "outputInventory");
            } finally {
                manualBusy = false;
            }
        }
        if (tag.contains("upgrades")) {
            upgrades.clear();
            upgrades.readFromNBT(tag, "upgrades");
        }
        if (level != null && !level.isClientSide()) {
            tryStartManualJob();
        }
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (int slot = 0; slot < GRID_SLOTS; slot++) {
            ItemStack stack = previewInventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
                previewInventory.setItemDirect(slot, ItemStack.EMPTY);
            }
        }
        ItemStack waiting = outputInventory.getStackInSlot(0);
        if (!waiting.isEmpty()) {
            drops.add(waiting.copy());
            outputInventory.setItemDirect(0, ItemStack.EMPTY);
        }
        for (int slot = 0; slot < upgrades.size(); slot++) {
            ItemStack card = upgrades.getStackInSlot(slot);
            if (!card.isEmpty()) {
                drops.add(card.copy());
            }
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        previewInventory.clear();
        outputInventory.clear();
        upgrades.clear();
    }
}
