package cn.dancingsnow.neoecoprototype1201.items;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.blocks.entity.ECOMachineCasingBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationCoolingControllerBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOFluidInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.util.ICellHost;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockBuildController;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockPlacementPlan;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockPlacementService;
import cn.dancingsnow.neoecoae.multiblock.placement.RequiredItem;
import cn.dancingsnow.neoecoae.multiblock.placement.WorldPlannedBlock;
import cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyCraftingDefinition;
import cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyStorageDefinition;
import cn.dancingsnow.neoecoprototype1201.multiblock.SimplifyOffTableMembers;
import cn.dancingsnow.neoecoprototype1201.Registration;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Works on a machine that has already been built, in two directions.
 *
 * <p><b>Along its edge</b> - eco's own one-click builder refuses to run on a formed machine
 * ({@code MultiBlockBuildController.autoBuild} returns on {@code isFormed}), so enlarging today means
 * tearing the whole thing down and building it again.</p>
 *
 * <p><b>Along its tier</b> - at the ceiling there is nothing left to grow, and the only way to a
 * higher tier is the same teardown, because the host block itself is registered per tier. Shift-click
 * a machine that is already at its ceiling and it swaps in place: the blocks that change with the tier
 * come back to the player first, then the higher tier's blocks are placed from what they carry.
 * Nothing is computed as a difference - the cost is simply the higher tier's own parts.</p>
 *
 * <p>Two things about eco's planner had to be worked around, and both only bite once the machine is
 * already formed - which is why upstream never trips over them:</p>
 *
 * <ul>
 * <li>{@code preview} compares whole block states ({@code existingState.equals(targetState)}), while
 * {@code ECOMachineCasingBlockEntity} writes its {@code invisible} property into the state when a
 * cluster forms. Every casing the cluster hides therefore stops matching the plan, and
 * {@code buildInstant} refuses outright on a non-empty conflict list. So the plan handed to it is
 * reclassified here: a position holding the block the plan wants, differing only in properties the
 * formation sets by itself, counts as reused rather than conflicting.</li>
 * <li>The plan never mentions the host cell at all - {@code preview} skips
 * {@code MultiBlockRotation.CONTROLLER_ANCHOR}, which is where the system block stands. A tier swap
 * therefore has to move the anchor by itself, and the anchor is also the block entity that owns the
 * build state, so the machine is re-formed through whatever block entity ends up in that cell.</li>
 * </ul>
 *
 * <p>Nothing is consumed and no block is broken unless every position the target shape needs is
 * already free, already holds the right block, or is one of the blocks this machine's own definition
 * claims and which the target shape wants differently.</p>
 */
public class SimplifyStructureExpansionCardItem extends Item {
    /**
     * Whether a shift-click spends paper and a blank pattern. The 1.21.1 line reads this from its server
     * config; this tree ships no config system, so it is pinned to that key's shipped default (true).
     */
    private static final boolean CARD_CONSUMES_ITEMS = true;

    /** How many lines of the shortfall list fit in an action bar before it stops being readable. */
    private static final int MAX_REPORTED_ITEMS = 4;

    /** The name eco's own {@code NEBlock.FORMED} is written under. Never copied across a swap. */
    private static final String FORMED_PROPERTY = "formed";

    /**
     * The upgrade ladder this card knows: only upward, and only to L9, which is a product call. Our
     * own L1 machines are not in here, so the card has nothing to say about them beyond "already at
     * the ceiling".
     *
     * <p>Written as comparisons rather than a static map on purpose. eco's definitions are singletons
     * whose ceiling comes off {@code NEConfig} when {@code NEMultiBlocks} is initialised, and a static
     * field here would trigger that during item registration - before the config has been read.</p>
     */
    private static @Nullable MultiBlockDefinition nextTier(MultiBlockDefinition current) {
        if (current == NEMultiBlocks.STORAGE_SYSTEM_L4 || current == NEMultiBlocks.STORAGE_SYSTEM_L6) {
            return NEMultiBlocks.STORAGE_SYSTEM_L9;
        }
        if (current == NEMultiBlocks.COMPUTATION_SYSTEM_L4
                || current == NEMultiBlocks.COMPUTATION_SYSTEM_L6) {
            return NEMultiBlocks.COMPUTATION_SYSTEM_L9;
        }
        if (current == NEMultiBlocks.CRAFTING_SYSTEM_L4 || current == NEMultiBlocks.CRAFTING_SYSTEM_L6) {
            return NEMultiBlocks.CRAFTING_SYSTEM_L9;
        }
        return null;
    }

    /**
     * The tier this click should land on. The expansion card climbs straight to the ceiling; a
     * {@link SimplifyMigrationDriveItem} overrides this to cover one rung and nothing else.
     */
    protected @Nullable MultiBlockDefinition targetOf(MultiBlockDefinition current) {
        return nextTier(current);
    }

    /** What to tell the player when {@link #targetOf} came back with nothing. */
    protected Component refusal(MultiBlockDefinition current, int length) {
        return Component.translatable("card.neoecoprototype1201.expansion.at_max", length);
    }

    /** Whether this card may still stretch a machine that is not at its ceiling yet. */
    protected boolean canGrow() {
        return true;
    }

    /** Whether the card itself is the price, so a successful click has to eat it. */
    protected boolean consumedOnSuccess() {
        return true;
    }

    /** Eats one held card after a successful click and marks the bag as owing its shell back. */
    private void payWith(ServerPlayer player, net.minecraft.world.InteractionHand hand, Owed owed) {
        if (player.isCreative()) {
            return;
        }
        var held = player.getItemInHand(hand);
        if (held.is(this)) {
            held.shrink(1);
            owed.paidAnItem();
        }
    }

    /** The bag label colour for the tier this host stands on, or 0 for plain. */
    public static int tierColour(@Nullable MultiBlockDefinition from) {
        if (from == cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyStorageDefinition.L1
                || from == cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyComputationDefinition.L1
                || from == SimplifyCraftingDefinition.L1) {
            return Registration.NAME_THEME_TIER_L1;
        }
        if (from == NEMultiBlocks.STORAGE_SYSTEM_L4 || from == NEMultiBlocks.COMPUTATION_SYSTEM_L4
                || from == NEMultiBlocks.CRAFTING_SYSTEM_L4) {
            return Registration.NAME_THEME_TIER_L4;
        }
        if (from == NEMultiBlocks.STORAGE_SYSTEM_L6 || from == NEMultiBlocks.COMPUTATION_SYSTEM_L6
                || from == NEMultiBlocks.CRAFTING_SYSTEM_L6) {
            return Registration.NAME_THEME_TIER_L6;
        }
        return 0;
    }

    /**
     * Whether a tier swap charges the player's inventory for the parts it changes. The expansion card
     * does - it is a builder, and its one-for-one ledger is what makes it safe to run on a loaded
     * machine. A rung card does not: the card itself is the price, so the click touches no inventory at
     * all and the swap has to be placed by hand instead of through eco's builder, which refuses to build
     * for a survival player it cannot bill.
     */
    protected boolean chargesParts() {
        return true;
    }

    /**
     * Whether the blocks a free tier swap takes out come back to the player as items. This does not control
     * mounted cells or stored patterns: those are rescued and returned either way.
     */
    protected boolean refundsReplacedBlocks() {
        return false;
    }

    /** Extra items this swap owes, captured before the old host is replaced and saved with the task. */
    protected List<ItemStack> swapRewards(@Nullable BlockEntity previous, ServerPlayer player) {
        return List.of();
    }

    /** What a free swap hands back for the non-host cells it moves. */
    static List<ItemStack> movedBlockRefunds(Level level, List<WorldPlannedBlock> moved,
                                             boolean refundReplacedBlocks) {
        return movedBlockRefunds(level, moved, refundReplacedBlocks,
                cn.dancingsnow.neoecoprototype1201.registration.ModRegistration
                        .ENERGIZED_COMPUTATION_CORE_BLOCK.get());
    }

    static List<ItemStack> movedBlockRefunds(Level level, List<WorldPlannedBlock> moved,
                                             boolean refundReplacedBlocks, Block energizedCore) {
        List<ItemStack> refunds = new ArrayList<>();
        for (WorldPlannedBlock entry : moved) {
            Block standing = level.getBlockState(entry.worldPos()).getBlock();
            if (standing == energizedCore
                    || (refundReplacedBlocks && standing.asItem() != Items.AIR)) {
                refunds.add(new ItemStack(standing.asItem()));
            }
        }
        return refunds;
    }

    /**
     * The line a finished swap prints. Each subclass chooses text that matches whether it returns the
     * replaced blocks, so the message never promises a refund the player will not see.
     */
    protected String upgradedKey() {
        return "card.neoecoprototype1201.expansion.upgraded";
    }

    /** The coloured default name, or null for the item's own lang text; see {@link #getName(ItemStack)}. */
    @Nullable
    private final Integer nameColor;

    public SimplifyStructureExpansionCardItem(Properties properties) {
        this(properties, null);
    }

    public SimplifyStructureExpansionCardItem(Properties properties, @Nullable Integer nameColor) {
        super(properties);
        this.nameColor = nameColor;
    }

    /**
     * A coloured name without an anvil rename. The 1.21.1 line writes these as an {@code ITEM_NAME} data
     * component; 1.20.1 has no components, and overriding the name is the same thing for the player - the
     * tooltip stays upright and the stack is not counted as renamed. Same shape as
     * {@link GreenCrystalMatrixItem} and {@link FumoItem}.
     */
    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        if (nameColor == null) {
            return super.getName(stack);
        }
        return net.minecraft.network.chat.Component.translatable(getDescriptionId())
                .withStyle(style -> style.withColor(nameColor));
    }

    /**
     * A target plan with eco's formation-flag mismatches moved off the conflict list.
     *
     * @param plan    the plan to hand over, with only genuinely foreign positions left conflicting
     * @param moved   positions holding this machine's own block that the target shape wants differently
     * @param bill    what the plan and {@code moved} together cost, merged per item
     * @param foreign a position that belongs to neither, which stops the whole card
     */
    private record Classified(MultiBlockPlacementPlan plan, List<WorldPlannedBlock> moved,
                              List<RequiredItem> bill, @Nullable BlockPos foreign) {
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        // Decided on both sides, from the world and the inventory alone, so client and server never
        // disagree about whether this click was the card's or the host's own panel.
        if (!(level.getBlockEntity(pos) instanceof MultiBlockBuildController.Host host)) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.FAIL;
        }
        grow(host, (ServerLevel) level, pos, serverPlayer, context.getHand());
        return InteractionResult.CONSUME;
    }

    /**
     * Whether a host holds work that a tier swap would destroy. eco tears the cluster down on a swap; any
     * job holding in-flight items loses them to the world instead of the network, which both strands the
     * AE2 job and can bury the server in dropped stacks. Two host families hold such work:
     *
     * <ul>
     *   <li>A crafting host with a worker batch executing. Read
     *       {@link cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster#getRunningBatchCount()},
     *       not the host's {@code getRunningThreadCount()} - the latter goes through the network cluster's
     *       cached capability snapshot and can still say zero right after a job starts. The cluster's count
     *       is a live long, with no cache in between. Fall back to the host's local count when no cluster.</li>
     *   <li>A computation host with an active crafting CPU. eco's computation cluster runs these CPUs and
     *       keeps their in-flight bytes in the threading cores; destroying the cluster kills them and dumps
     *       their items. {@code getActiveCPUCount()} counts CPUs that have a job or remaining items, and
     *       in a network sums every member's count, so it catches work on this host even when the cluster
     *       is networked.</li>
     * </ul>
     *
     * Storage hosts hold no such work and stay out of the answer.
     */
    public static boolean hasCraftingWork(MultiBlockBuildController.Host host) {
        if (host instanceof ECOCraftingSystemBlockEntity crafting) {
            var cluster = crafting.getCluster();
            if (cluster != null && cluster.getRunningBatchCount() > 0) {
                return true;
            }
            return crafting.getLocalRunningThreadCount() > 0;
        }
        if (host instanceof ECOComputationSystemBlockEntity computing) {
            var cluster = computing.getCluster();
            return cluster != null && cluster.getActiveCPUCount() > 0;
        }
        return false;
    }

    private void grow(MultiBlockBuildController.Host host, ServerLevel level, BlockPos pos,
                      ServerPlayer player, net.minecraft.world.InteractionHand hand) {
        Owed owed = new Owed(player, 0);
        if (!host.canPlayerInteract(player) || host.isBuildInProgress()
                || MigrationManager.isMigrating(level, pos)) {
            say(player, "card.neoecoprototype1201.expansion.busy");
            return;
        }
        // A tier swap destroys the cluster; a grow rebuilds it. Either one on a host with a batch
        // executing drops that job on the floor while its AE2 CPU waits forever, which reads to the player
        // as a stuck terminal (and to the watchdog as a saturated server). Refuse before touching anything:
        // no block moves and the card is not spent, so retrying after the batch finishes just works.
        if (hasCraftingWork(host)) {
            say(player, "card.neoecoprototype1201.expansion.crafting_busy");
            return;
        }
        MultiBlockDefinition definition = host.getBuildDefinition();
        if (definition == null) {
            say(player, "card.neoecoprototype1201.expansion.no_definition");
            return;
        }
        // Whether this is a machine at all is the cluster's answer, not the plan's. A definition can name
        // only one block per cell, while the calculators take either interface kind and the computation
        // one lets an energized core wear a casing cell - so measuring formation off the table used to
        // call a running machine unformed. See SimplifyOffTableMembers.
        if (!host.isFormed()) {
            say(player, "card.neoecoprototype1201.expansion.not_formed");
            return;
        }
        int target = definition.getExpandMax();
        // selectedBuildLength is the panel's pending choice, not the size of what stands here - eco
        // initialises it to the ceiling, so reading it made every machine that never had its slider
        // moved look already maxed out. The size has to come off the world.
        Measured measured = largestSatisfiedLength(host, level, pos, definition, target);
        int current = measured.length();
        if (current < definition.getExpandMin()) {
            if (measured.blocked() == null) {
                // Formed, but the shape needs cells that hold nothing: "build it, or fill the gaps" is
                // still the truth to tell here.
                say(player, "card.neoecoprototype1201.expansion.not_formed");
                return;
            }
            // Formed, yet something that is not a member of this machine stands in a cell the shape
            // wants, and the coordinates are the only part of that a player can act on.
            reportBlocked(player, measured.blocked());
            return;
        }
        if (current >= target) {
            upgradeTier(host, level, pos, player, definition, current, hand);
            return;
        }
        // A card that only changes tiers must leave a short machine exactly as it found it - and must
        // not eat itself doing nothing, which is why this is checked before any block is touched.
        if (!canGrow()) {
            say(player, Component.translatable("card.neoecoprototype1201.upgrade.not_full", target));
            return;
        }

        Classified grown = classify(preview(host, level, pos, definition, target),
                plannedByPosition(preview(host, level, pos, definition, current)), level, false);
        if (grown.foreign() != null) {
            reportBlocked(player, grown.foreign());
            return;
        }
        MultiBlockPlacementPlan plan = grown.plan();
        List<RequiredItem> net = netted(grown.bill(), reclaimed(grown.moved(), level));
        if (!player.isCreative() && !MultiBlockPlacementService.hasRequiredItems(player, net)) {
            Component missing = shortfall(net);
            say(player, Component.translatable("card.neoecoprototype1201.expansion.short_of", missing));
            handOverTicket(player, owed, growWorkOrder(definition), net, missing);
            owed.seal(level, pos);
            return;
        }
        // Paid for first, so a player who cannot afford the larger shape keeps the machine they had.
        // Growing re-uses the blocks this machine already holds and eco's builder bills the whole bigger
        // shape, so the refund has to land in the inventory before it runs; whatever is left over goes
        // into the click's bag.
        var pending = giveNow(player, takeOut(level, player, positionsOf(grown.moved())));

        host.setSelectedBuildLength(target);
        if (!MultiBlockPlacementService.buildInstant(level, plan, player)) {
            // buildInstant only refuses here because a placement failed part-way through, so the
            // structure really did change. Re-form anyway: leaving the length bumped without telling
            // the cluster is the worse failure.
            host.rebuildAfterBuild();
            owed.bagAll(giveNow(player, pending));
            owed.seal(level, pos);
            say(player, "card.neoecoprototype1201.expansion.partly_built");
            return;
        }
        host.rebuildAfterBuild();
        owed.bagAll(giveNow(player, pending));
        if (consumedOnSuccess()) {
            payWith(player, hand, owed);
        }
        owed.seal(level, pos);
        say(player, Component.translatable("card.neoecoprototype1201.expansion.grown", target,
                plan.getMissingBlocks().size()));
    }

    /**
     * Swaps an already-maxed machine up a tier without touching its size or its shape.
     *
     * <p>The three system families keep one geometry per family and vary only which block fills the
     * tier-bearing cells, so "what changes with the tier" is read off the two plans for the same
     * length rather than from a list of blocks: energy cells for storage, threading and parallel
     * cores plus the cooling controller for computation, parallel cores for crafting, and the host
     * block itself - which is the anchor, and so appears in neither plan.</p>
     */
    private void upgradeTier(MultiBlockBuildController.Host host, ServerLevel level, BlockPos pos,
                             ServerPlayer player, MultiBlockDefinition current, int length,
                             net.minecraft.world.InteractionHand hand) {
        Owed owed = new Owed(player, tierColour(current));
        MultiBlockDefinition target = targetOf(current);
        if (target == null) {
            say(player, refusal(current, length));
            return;
        }
        BlockState anchor = anchorTarget(host, level, pos, target);
        if (anchor == null) {
            say(player, "card.neoecoprototype1201.expansion.upgrade.shape");
            return;
        }
        Classified swap = classify(preview(host, level, pos, target, length),
                plannedByPosition(preview(host, level, pos, current, length)), level, true);
        if (swap.foreign() != null) {
            reportBlocked(player, swap.foreign());
            return;
        }
        if (!chargesParts()) {
            swapInPlace(level, pos, anchor, swap, player, hand, current, target, owed);
            return;
        }
        List<RequiredItem> bill = new ArrayList<>(swap.bill());
        mergeItem(bill, new ItemStack(anchor.getBlock().asItem()));
        List<RequiredItem> net = netted(bill, upgradeReclaimed(swap.moved(), level, pos));
        if (!player.isCreative() && !MultiBlockPlacementService.hasRequiredItems(player, net)) {
            Component missing = shortfall(net);
            say(player, Component.translatable("card.neoecoprototype1201.expansion.short_of", missing));
            handOverTicket(player, owed, upgradeWorkOrder(target), net, missing);
            owed.seal(level, pos);
            return;
        }

        Map<BlockPos, List<ItemStack>> contents = rescueContents(swap.moved(), level, pos);
        List<BlockPos> swapPositions = positionsOf(swap.moved());
        swapPositions.add(pos);
        var pending = takeOut(level, player, swapPositions);
        if (!MultiBlockPlacementService.buildInstant(level, swap.plan(), player)) {
            finishAnchor(level, pos, anchor, player);
            returnContents(level, contents, owed);
            owed.bagAll(pending);
            owed.seal(level, pos);
            say(player, "card.neoecoprototype1201.expansion.partly_built");
            return;
        }
        // The host block is not in the plan, so eco's builder never bills or consumes it. Taking it
        // after the rest is only safe because the bill above was checked with it included.
        if (!player.isCreative() && !consumeOne(player, new ItemStack(anchor.getBlock().asItem()))) {
            finishAnchor(level, pos, anchor, player);
            returnContents(level, contents, owed);
            owed.bagAll(pending);
            owed.seal(level, pos);
            say(player, "card.neoecoprototype1201.expansion.upgrade.host_missing");
            return;
        }
        level.setBlock(pos, anchor, Block.UPDATE_ALL);
        rebuildHost(level, pos);
        returnContents(level, contents, owed);
        owed.bagAll(pending);
        if (consumedOnSuccess()) {
            payWith(player, hand, owed);
        }
        owed.seal(level, pos);
        say(player, Component.translatable(upgradedKey(),
                tierLabel(target), swap.moved().size() + 1));
    }

    /**
     * Puts a tier swap in without touching anyone's inventory, because the rung card is the whole price:
     * there is nothing to bill and nothing to hand back, so writing the positions from the plan is both
     * simpler and the only option - eco's builder refuses to build for a survival player it cannot
     * charge, which is exactly the gate the expansion card needs and this one does not.
     *
     * <p>Mounted cells and stored patterns are rescued and returned whichever way
     * {@link #refundsReplacedBlocks()} answers. A switched-off refund must not turn a tier change into a
     * way to delete what the machine holds.</p>
     */
    private void swapInPlace(ServerLevel level, BlockPos pos, BlockState anchor, Classified swap,
                             ServerPlayer player, net.minecraft.world.InteractionHand hand,
                             MultiBlockDefinition current, MultiBlockDefinition target, Owed owed) {
        BlockEntity previous = level.getBlockEntity(pos);
        Map<BlockPos, List<ItemStack>> contents = rescueContents(swap.moved(), level, pos, false);
        owed.bagAll(swapRewards(previous, player));
        List<ItemStack> refunds = movedBlockRefunds(level, swap.moved(), refundsReplacedBlocks());
        if (refundsReplacedBlocks()) {
            Item hostItem = level.getBlockState(pos).getBlock().asItem();
            if (hostItem != Items.AIR) {
                refunds.add(new ItemStack(hostItem));
            }
        }
        if (consumedOnSuccess()) {
            payWith(player, hand, owed);
        }
        MigrationManager.start(level, pos, anchor, swap.moved(), swap.plan().getAllBlocks(), contents,
                refunds, owed, player, SimplifyMigrationDriveItem.targetTierColor(target),
                upgradedKey(), tierLabel(target));
    }

    /**
     * The tier a definition climbs to, read off its own host block id
     * ({@code neoecoae:storage_system_l6} to {@code L6}). A block id with no such suffix is reported as
     * its own path rather than guessed at, so a message never invents a tier number.
     */
    private static String tierLabel(MultiBlockDefinition definition) {
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(definition.getOwner().value()).getPath();
        java.util.regex.Matcher found = java.util.regex.Pattern.compile("l(\\d+)\\w*$")
                .matcher(path);
        return found.find() ? "L" + found.group(1) : path;
    }

    /**
     * The higher tier's host block, wearing this machine's own orientation.
     *
     * <p>Returns null when the target tier does not want the machine at this size - the ceiling is a
     * config value read per family, so the two tiers of one family only agree while the config holds
     * still between them - or when the block has no item to pay for it with.</p>
     */
    private @Nullable BlockState anchorTarget(MultiBlockBuildController.Host host, Level level,
                                              BlockPos pos, MultiBlockDefinition target) {
        int length = largestSatisfiedLength(host, level, pos, host.getBuildDefinition(),
                target.getExpandMax()).length();
        if (length < 0 || length != target.getExpandMax()) {
            return null;
        }
        Block anchorBlock = target.getOwner().value();
        if (anchorBlock.asItem() == Items.AIR) {
            return null;
        }
        return carryOver(level.getBlockState(pos), anchorBlock.defaultBlockState());
    }

    /**
     * The blocks the card hands back before it builds the bigger shape: every position it moves, plus -
     * when the click swaps tiers - the host block itself. They are not a cost, so they come back out of
     * the work order's input list; the loop above only ever runs while those blocks still stand.
     */
    private List<ItemStack> reclaimed(List<WorldPlannedBlock> moved, Level level) {
        List<ItemStack> back = new ArrayList<>(moved.size());
        for (WorldPlannedBlock position : moved) {
            back.add(new ItemStack(level.getBlockState(position.worldPos()).getBlock().asItem()));
        }
        return back;
    }

    private List<ItemStack> upgradeReclaimed(List<WorldPlannedBlock> moved, Level level, BlockPos host) {
        List<ItemStack> back = reclaimed(moved, level);
        back.add(new ItemStack(level.getBlockState(host).getBlock().asItem()));
        return back;
    }

    /** {@code bill} with each reclaimed stack subtracted from the entry for the same item. */
    private static List<RequiredItem> netted(List<RequiredItem> bill, List<ItemStack> back) {
        List<RequiredItem> net = new ArrayList<>(bill);
        for (ItemStack given : back) {
            for (int i = 0; i < net.size(); i++) {
                RequiredItem entry = net.get(i);
                if (!ItemStack.isSameItemSameTags(entry.stack(), given)) {
                    continue;
                }
                long left = entry.count() - given.getCount();
                if (left <= 0) {
                    net.remove(i);
                } else {
                    net.set(i, new RequiredItem(entry.stack(), (int) left));
                }
                break;
            }
        }
        return net;
    }

    /**
     * The work order for this machine: one registered item per definition the card can be pointed at.
     * They have to be registered items and not renamed paper because all an AE2 pattern can hold is
     * {@code GenericStack(AEKey, long)} - an id and an amount - so a name written on a stack would not
     * survive being produced by the very recipe it names.
     */
    /**
     * Inert on this line, on purpose: the growth half of this engine hands the player a work order for the
     * shape it just built, and the 1.20.1 tree ships none of that family. The four migration drives never ask
     * for one - they answer {@code canGrow() = false} - so nothing reaches here from them, and a null answer
     * makes {@link #handOverTicket} leave the inventory exactly alone (it spends paper and a blank pattern
     * only on the ticket path). Porting the work orders themselves would be its own job; the drives do not
     * need it.
     */
    private static @Nullable Item growWorkOrder(MultiBlockDefinition definition) {
        // Trinity stays unported on this line, so its row is absent here; everything else the 1.21.1
        // card answers is answered the same way.
        if (definition == cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyStorageDefinition.L1) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_L1_STORAGE.get();
        }
        if (definition == cn.dancingsnow.neoecoprototype1201.multiblock.definition.SimplifyCraftingDefinition.L1) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_F1_CRAFTING.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.STORAGE_SYSTEM_L4) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_STORAGE_L4.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.STORAGE_SYSTEM_L6) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_STORAGE_L6.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.STORAGE_SYSTEM_L9) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_STORAGE_L9.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.COMPUTATION_SYSTEM_L4) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_COMPUTATION_L4.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.COMPUTATION_SYSTEM_L6) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_COMPUTATION_L6.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.COMPUTATION_SYSTEM_L9) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_COMPUTATION_L9.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.CRAFTING_SYSTEM_L4) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_CRAFTING_L4.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.CRAFTING_SYSTEM_L6) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_CRAFTING_L6.get();
        }
        if (definition == cn.dancingsnow.neoecoae.all.NEMultiBlocks.CRAFTING_SYSTEM_L9) {
            return Registration.SIMPLIFY_WORK_ORDER_GROW_CRAFTING_L9.get();
        }
        return null;
    }

    /** The work order for the tier this click was heading to; every tier the card climbs to has one. */
    /**
     * Inert for the same reason as {@link #growWorkOrder}: the L9 upgrade tickets belong to the card family
     * this line does not ship. The drives answer null here too by never reaching it - a disk climbs a rung
     * rather than filing a ticket for one - so the swap path stays whole either way.
     */
    private static @Nullable Item upgradeWorkOrder(MultiBlockDefinition target) {
        // The L9 upgrade tickets: same rows the 1.21.1 card answers minus Trinity, which is not here.
        if (target == cn.dancingsnow.neoecoae.all.NEMultiBlocks.STORAGE_SYSTEM_L9) {
            return Registration.SIMPLIFY_WORK_ORDER_UPGRADE_STORAGE_L9.get();
        }
        if (target == cn.dancingsnow.neoecoae.all.NEMultiBlocks.COMPUTATION_SYSTEM_L9) {
            return Registration.SIMPLIFY_WORK_ORDER_UPGRADE_COMPUTATION_L9.get();
        }
        if (target == cn.dancingsnow.neoecoae.all.NEMultiBlocks.CRAFTING_SYSTEM_L9) {
            return Registration.SIMPLIFY_WORK_ORDER_UPGRADE_CRAFTING_L9.get();
        }
        return null;
    }

    /**
     * What a refused click leaves behind is a pair: the machine's work order, and a processing pattern
     * that turns the parts this step still needs into one more of those work orders. The direction is not a style choice - a pattern that ate
     * the ticket instead would turn one blank pattern into 48 drives and cells, which is what he caught
     * in game. The work order is therefore always the output, and the pattern is what tells the network
     * what "paid for" costs.
     *
     * <p>Both costs - the sheet the ticket is written on and the blank pattern the recipe is stored on -
     * are checked before either is taken, and each refusal says so out loud: a silent return here reads
     * to the player as a broken card.</p>
     */
    private void handOverTicket(ServerPlayer player, Owed owed, @Nullable Item workOrder,
                                List<RequiredItem> bill, Component missing) {
        if (workOrder == null) {
            return;
        }
        if (CARD_CONSUMES_ITEMS) {
            ItemStack paper = new ItemStack(Items.PAPER);
            ItemStack blank = new ItemStack(AEItems.BLANK_PATTERN.asItem());
            if (MultiBlockPlacementService.countMatchingItems(player, paper) <= 0) {
                say(player, Component.translatable("card.neoecoprototype1201.expansion.no_paper", missing));
                return;
            }
            if (MultiBlockPlacementService.countMatchingItems(player, blank) <= 0) {
                say(player, Component.translatable("card.neoecoprototype1201.expansion.no_blank", missing));
                return;
            }
            if (!consumeOne(player, paper) || !consumeOne(player, blank)) {
                return;
            }
        }
        owed.bag(new ItemStack(workOrder));
        List<GenericStack> inputs = new ArrayList<>(bill.size());
        long parts = 0;
        for (RequiredItem required : bill) {
            inputs.add(new GenericStack(AEItemKey.of(required.stack().getItem()), required.count()));
            parts += required.count();
        }
        owed.bag(PatternDetailsHelper.encodeProcessingPattern(
                inputs.toArray(new GenericStack[0]),
                new GenericStack[]{new GenericStack(AEItemKey.of(workOrder), 1)}));
        say(player, Component.translatable("card.neoecoprototype1201.expansion.pattern", parts));
    }

    /**
     * Removes one of {@code wanted} from the player's own inventory - the nine hotbar slots, the
     * twenty-seven above them and the off hand, which is the scope eco's own {@code hasRequiredItems}
     * checks against.
     */
    private static boolean consumeOne(Player player, ItemStack wanted) {
        Inventory inventory = player.getInventory();
        List<ItemStack> haystack = new ArrayList<>(inventory.items);
        haystack.add(inventory.offhand.get(0));
        for (ItemStack stack : haystack) {
            if (ItemStack.isSameItemSameTags(stack, wanted)) {
                stack.shrink(1);
                inventory.setChanged();
                return true;
            }
        }
        return false;
    }

    /**
     * The largest shape length the world already satisfies at this host, and the first position that
     * stopped it fitting.
     *
     * <p>Read off the world rather than off {@code selectedBuildLength}: a satisfied shape is one
     * whose plan needs nothing placed and whose only conflicts are positions already holding a block
     * this machine accepts. That is the size of the machine standing here, which is what both "grow it"
     * and "change its tier" have to be measured against.</p>
     */
    private Measured largestSatisfiedLength(MultiBlockBuildController.Host host, Level level, BlockPos pos,
                                            @Nullable MultiBlockDefinition definition, int max) {
        if (definition == null) {
            return new Measured(-1, null);
        }
        BlockPos blocked = null;
        for (int length = max; length >= definition.getExpandMin(); length--) {
            Classified satisfied = classify(preview(host, level, pos, definition, length), Map.of(),
                    level, false);
            if (satisfied.foreign() == null && satisfied.moved().isEmpty()
                    && satisfied.plan().getMissingBlocks().isEmpty()) {
                return new Measured(length, null);
            }
            if (blocked == null) {
                blocked = satisfied.foreign();
            }
        }
        return new Measured(definition.getExpandMin() - 1, blocked);
    }

    /** What the world says about this host's size, plus the cell that made the answer "no". */
    private record Measured(int length, @Nullable BlockPos blocked) { }

    /**
     * Moves the positions eco's own formation wrote off the conflict list, splits what is left into
     * "ours to move" and "not ours to touch", and prices what is moved.
     *
     * <p>A conflict is ignored when the standing block is the block the target shape wants there - the
     * two then differ at most by properties the cluster sets on itself, which is not a reason to
     * refuse - or when it is the other kind this family's calculator accepts in that cell, which the
     * shape cannot ask for at all (see {@code SimplifyOffTableMembers}). Otherwise it is queued to move
     * when the standing block is one this machine claims at its current size: the outer shell, when
     * growing ({@code tiered} is false and the block has to hold nothing), or any block the next tier
     * wants in a different shape, when swapping tiers. Anything
     * else stops the card - a drive that somehow ended up in the way must never be broken with cells
     * inside it.</p>
     */
    private Classified classify(MultiBlockPlacementPlan plan, Map<BlockPos, WorldPlannedBlock> owned,
                                Level level, boolean tiered) {
        Map<BlockPos, WorldPlannedBlock> wanted = plannedByPosition(plan);
        List<WorldPlannedBlock> moved = new ArrayList<>();
        List<WorldPlannedBlock> missing = new ArrayList<>(plan.getMissingBlocks());
        List<RequiredItem> bill = new ArrayList<>(plan.getRequiredItems());
        Set<BlockPos> settled = new HashSet<>();
        int reusedAsIs = 0;
        for (BlockPos conflict : plan.getConflictPositions()) {
            BlockState standing = level.getBlockState(conflict);
            WorldPlannedBlock wantBlock = wanted.get(conflict);
            BlockState want = wantBlock == null ? null : wantBlock.targetState();
            if (want == null) {
                return refused(plan, conflict);
            }
            // Checked before anything about ownership: a position holding the very block the target
            // shape wants differs at most by what formation writes, and that is no reason to refuse.
            // The caller that measures the machine's current size passes no ownership map at all, so
            // putting this check after the ownership test would make every formed machine look unbuilt.
            // The second half of the test is the same argument for a cell whose two legal kinds a plan
            // can only name one of; the caller has already heard isFormed() say yes, so nothing here
            // lets a machine that came apart pass as built.
            if (standing.getBlock() == want.getBlock()
                    || SimplifyOffTableMembers.alternatesFor(want.getBlock())
                            .contains(standing.getBlock())) {
                reusedAsIs++;
                settled.add(conflict);
                continue;
            }
            // A cell this machine owns can also be worn by a block no plan is able to name there. It is
            // still ours to move, and the bigger or higher shape wants its own block in that cell, so
            // this only lets the card pick the member up instead of stopping on it.
            WorldPlannedBlock mine = owned.get(conflict);
            if (mine == null || !(mine.targetState().getBlock() == standing.getBlock()
                    || SimplifyOffTableMembers.isOffTableMember(standing.getBlock()))) {
                return refused(plan, conflict);
            }
            // A shell the bigger shape wants elsewhere, or a block whose tier is written into its id.
            // A block with no item to give back for is not ours to move at all.
            if (standing.getBlock().asItem() == Items.AIR
                    || (tiered ? want.getBlock() == mine.targetState().getBlock()
                    : !isShell(level, conflict))) {
                return refused(plan, conflict);
            }
            WorldPlannedBlock replacement = new WorldPlannedBlock(conflict, want,
                    wantBlock.requiredItem().copy());
            moved.add(replacement);
            missing.add(replacement);
            mergeItem(bill, replacement.requiredItem());
            settled.add(conflict);
        }
        if (settled.isEmpty()) {
            return new Classified(plan, moved, bill, null);
        }
        List<BlockPos> stillConflicting = new ArrayList<>(plan.getConflictPositions());
        stillConflicting.removeAll(settled);
        return new Classified(new MultiBlockPlacementPlan(plan.getAllBlocks(), missing, stillConflicting,
                bill, plan.getReusedBlockCount() + reusedAsIs), moved, bill, null);
    }

    private static Classified refused(MultiBlockPlacementPlan plan, BlockPos foreign) {
        return new Classified(plan, List.of(), List.of(), foreign);
    }

    /**
     * Whether a position holds one of the two blocks that can stand in the outer column and carry
     * nothing: eco's casing, and the computation system's cooling controller - {@code
     * createComputationSystem} puts the cooler in that column while the other two systems put only
     * casings there.
     *
     * <p>Both are safe to move. A casing's block entity is what writes the {@code invisible} property
     * and holds no items, and the cooling controller's is just {@code tier} plus {@code mirrored}
     * (checked against the 21.2.1 jar, not inferred).</p>
     */
    private static boolean isShell(Level level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity == null || blockEntity instanceof ECOMachineCasingBlockEntity
                || blockEntity instanceof ECOComputationCoolingControllerBlockEntity;
    }

    /**
     * Hands one block back, item for block.
     *
     * <p>Deliberately not {@code Block#getDrops}: the card is what is in hand while this runs, so a
     * drop table that asks for a tool would silently return nothing and the player would pay for the
     * bigger shape with blocks they never got.</p>
     */
    private void giveBack(Level level, BlockPos pos, ServerPlayer player) {
        Block itemised = level.getBlockState(pos).getBlock();
        level.destroyBlock(pos, false, player);
        if (player.isCreative() || itemised.asItem() == Items.AIR) {
            return;
        }
        handTo(level, pos, new ItemStack(itemised.asItem()), player);
    }

    /** Into the inventory first, on the floor second - a reclaimed block must never just vanish. */
    protected static void handTo(Level level, BlockPos where, ItemStack stack, ServerPlayer player) {
        if (!player.getInventory().add(stack.copy())) {
            level.addFreshEntity(new ItemEntity(level, where.getX() + 0.5D, where.getY() + 0.5D,
                    where.getZ() + 0.5D, stack.copy()));
        }
    }

    /**
     * The items that belong to a position rather than to its block: one cell mounted in a drive of either
     * kind (our drives and eco's both implement the same host interface, so one check covers the pair), and
     * every pattern in a bus - whose handler is public and is the same class on both sides of the ladder, so
     * the patterns keep their pages instead of dying with the block.
     *
     * <p>The machine interface is deliberately not carried, and this is a decision rather than an oversight:
     * eco opens its slots for reading only ({@code getPatternInterfaceStack(int)}; the setters are private and
     * the writable one wants an RPC sender), so a swap resets one interface - its stored settings and
     * anything held in its 63 planning filters and 54 pattern slots. That is the price accepted for keeping
     * the other 88 cells' contents, and the disk's success line says so to the player in one clause
     * ({@code card.neoecoprototype1201.migration.upgraded}). Do not "fix" this by quietly dropping the slots or
     * by refusing every swap whose interface is loaded - a fixture cannot even test it, because there is no
     * door to put something in.</p>
     */
    private static List<ItemStack> carriedContent(Level level, BlockPos where) {
        return carriedContent(level, where, true);
    }

    static List<ItemStack> carriedContent(Level level, BlockPos where, boolean remove) {
        List<ItemStack> taken = new ArrayList<>();
        BlockEntity blockEntity = level.getBlockEntity(where);
        if (blockEntity == null) {
            return taken;
        }
        if (blockEntity instanceof ICellHost host) {
            // An empty drive answers null rather than an empty stack, and that used to be enough to
            // bring a whole tooltip down, so both shapes are treated as "nothing mounted".
            ItemStack cell = host.getCellStack();
            if (cell == null || cell.isEmpty()) {
                return taken;
            }
            if (!remove) {
                taken.add(cell.copy());
                return taken;
            }
            // Clearing is null-only here: our drive's own setCellStack javadoc says an empty stack is
            // refused as "invalid input", so passing EMPTY leaves the cell mounted and turns a copy into
            // a duplicate - which is exactly what this line used to do on a real machine.
            host.setCellStack(null);
            ItemStack stillThere = host.getCellStack();
            if (stillThere == null || stillThere.isEmpty()) {
                taken.add(cell.copy());
            }
            // If it is still mounted (eco gates extraction while a matrix is locked by infinite mode),
            // leave it alone: the block's own removal path deals with a cell it can hold onto, and taking a
            // copy anyway is how one matrix becomes two.
            return taken;
        }
        if (blockEntity instanceof ECOCraftingPatternBusBlockEntity bus) {
            // itemHandler is a paged view (its own class maps through toActualSlot), so reading it sees
            // one screenful of a 22-bus machine and quietly leaves the other pages to die with the block.
            var slots = bus.getPatternSlotInventory();
            for (int slot = 0; slot < slots.size(); slot++) {
                ItemStack stored = slots.getStackInSlot(slot);
                if (stored.isEmpty()) {
                    continue;
                }
                taken.add(stored.copy());
                if (remove) {
                    slots.setItemDirect(slot, ItemStack.EMPTY);
                }
            }
            return taken;
        }
        if (blockEntity instanceof ECOFluidInputHatchBlockEntity hatch) {
            var upgrades = hatch.getUpgrades();
            for (int slot = 0; slot < upgrades.size(); slot++) {
                ItemStack stored = upgrades.getStackInSlot(slot);
                if (stored.isEmpty()) {
                    continue;
                }
                taken.add(stored.copy());
                if (remove) {
                    upgrades.setItemDirect(slot, ItemStack.EMPTY);
                }
            }
            return taken;
        }
        return taken;
    }

    static void removeContents(Level level, BlockPos where) {
        carriedContent(level, where, true);
    }

    private static Map<BlockPos, List<ItemStack>> rescueContents(List<WorldPlannedBlock> moved,
                                                                 Level level, BlockPos host) {
        return rescueContents(moved, level, host, true);
    }

    private static Map<BlockPos, List<ItemStack>> rescueContents(List<WorldPlannedBlock> moved,
                                                                 Level level, BlockPos host, boolean remove) {
        Map<BlockPos, List<ItemStack>> contents = new LinkedHashMap<>();
        for (WorldPlannedBlock position : moved) {
            List<ItemStack> taken = carriedContent(level, position.worldPos(), remove);
            if (!taken.isEmpty()) {
                contents.put(position.worldPos(), taken);
            }
        }
        List<ItemStack> atHost = carriedContent(level, host, remove);
        if (!atHost.isEmpty()) {
            contents.put(host, atHost);
        }
        return contents;
    }

    static List<ItemStack> restoreContents(Level level, BlockPos where, List<ItemStack> stacks) {
        List<ItemStack> remaining = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (!tryReturnContent(level, where, stack)) {
                remaining.add(stack);
            }
        }
        return remaining;
    }

    static void returnContents(Level level, Map<BlockPos, List<ItemStack>> contents, Owed owed) {
        contents.forEach((where, stacks) -> stacks.forEach(stack -> {
            if (!tryReturnContent(level, where, stack)) {
                owed.bag(stack);
            }
        }));
    }

    private static boolean tryReturnContent(Level level, BlockPos where, ItemStack stack) {
        if (level.getBlockEntity(where) instanceof ICellHost host) {
            var free = host.getCellStack();
            if ((free == null || free.isEmpty()) && host.isItemValid(stack)) {
                host.setCellStack(stack);
                return true;
            }
        }
        if (level.getBlockEntity(where) instanceof ECOCraftingPatternBusBlockEntity bus) {
            // The slot numbers here are the backing inventory's, because that is what was read out - and
            // they are put back through the bus's own setter so it re-reads the pattern list instead of
            // holding a stack the grid never heard of.
            var slots = bus.getPatternSlotInventory();
            for (int slot = 0; slot < slots.size(); slot++) {
                if (slots.getStackInSlot(slot).isEmpty()) {
                    bus.setPatternDirect(slot, stack);
                    return true;
                }
            }
        }
        if (level.getBlockEntity(where) instanceof ECOFluidInputHatchBlockEntity hatch) {
            var upgrades = hatch.getUpgrades();
            for (int slot = 0; slot < upgrades.size(); slot++) {
                if (upgrades.getStackInSlot(slot).isEmpty()
                        && upgrades.insertItem(slot, stack.copy(), false).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<BlockPos> positionsOf(List<WorldPlannedBlock> moved) {
        List<BlockPos> positions = new ArrayList<>(moved.size());
        for (WorldPlannedBlock position : moved) {
            positions.add(position.worldPos());
        }
        return positions;
    }

    /** Takes every position out of the world and returns what stood there, merged per block. */
    private static List<ItemStack> takeOut(Level level, @Nullable Player player, List<BlockPos> positions) {
        Map<Item, Integer> merged = new LinkedHashMap<>();
        for (BlockPos position : positions) {
            Block taken = level.getBlockState(position).getBlock();
            Item asItem = taken.asItem();
            level.destroyBlock(position, false, player);
            if (asItem != Items.AIR) {
                merged.merge(asItem, 1, Integer::sum);
            }
        }
        List<ItemStack> stacks = new ArrayList<>(merged.size());
        merged.forEach((item, count) -> {
            int left = count;
            while (left > 0) {
                ItemStack stack = new ItemStack(item);
                stack.setCount(Math.min(left, stack.getMaxStackSize()));
                stacks.add(stack);
                left -= stack.getCount();
            }
        });
        return stacks;
    }

    /** Puts the refund into the player's own bag, and returns whatever still had nowhere to go. */
    private static List<ItemStack> giveNow(ServerPlayer player, List<ItemStack> stacks) {
        if (player.isCreative() || stacks.isEmpty()) {
            return new ArrayList<>();
        }
        List<ItemStack> stuck = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (!player.getInventory().add(stack.copy())) {
                stuck.add(stack.copy());
            }
        }
        return stuck;
    }

    /** What the list holds, merged per item and split again at each item's own stack limit. */
    private static List<ItemStack> mergedForBag(List<ItemStack> stacks) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            int left = stack.getCount();
            for (ItemStack entry : merged) {
                if (left == 0 || !ItemStack.isSameItem(entry, stack)) {
                    continue;
                }
                int moved = Math.min(entry.getMaxStackSize() - entry.getCount(), left);
                if (moved > 0) {
                    entry.setCount(entry.getCount() + moved);
                    left -= moved;
                }
            }
            while (left > 0) {
                int moved = Math.min(left, stack.getMaxStackSize());
                ItemStack rest = stack.copy();
                rest.setCount(moved);
                merged.add(rest);
                left -= moved;
            }
        }
        return merged;
    }

    /**
     * What one click owes the player, gathered so it leaves as a single backup drive instead of a floor
     * covered in one-count drops. A paid bag owes the empty migration drive shell back when poured out.
     */
    static final class Owed {
        private final List<ItemStack> stacks = new ArrayList<>();
        private final @Nullable ServerPlayer player;
        private final @Nullable UUID playerId;
        private final int nameColour;
        private boolean paid;

        Owed(ServerPlayer player, int nameColour) {
            this.player = player;
            this.playerId = player.getUUID();
            this.nameColour = nameColour;
        }

        private Owed(@Nullable ServerPlayer player, @Nullable UUID playerId, int nameColour) {
            this.player = player;
            this.playerId = playerId;
            this.nameColour = nameColour;
        }

        static Owed restore(@Nullable ServerPlayer player, UUID playerId, int nameColour,
                            boolean paid, List<ItemStack> stacks) {
            Owed owed = new Owed(player, playerId, nameColour);
            owed.paid = paid;
            owed.bagAll(stacks);
            return owed;
        }

        Snapshot snapshot() {
            return new Snapshot(playerId, nameColour, paid, stacks.stream().map(ItemStack::copy).toList());
        }

        record Snapshot(@Nullable UUID player, int colour, boolean paid, List<ItemStack> stacks) {
        }

        void paidAnItem() {
            paid = true;
        }

        void bag(ItemStack stack) {
            if (!stack.isEmpty()) {
                stacks.add(stack.copy());
            }
        }

        void bagAll(List<ItemStack> refund) {
            refund.forEach(this::bag);
        }

        void seal(ServerLevel level, BlockPos anchor) {
            if (stacks.isEmpty()) {
                if (paid) {
                    handShell(level, anchor);
                }
                return;
            }
            List<ItemStack> merged = mergedForBag(stacks);
            stacks.clear();
            var bag = BackupDriveItem.withContents(merged);
            if (nameColour != 0) {
                BackupDriveItem.wearTier(bag, nameColour);
            }
            if (paid) {
                BackupDriveItem.oweShell(bag);
            }
            var handed = player != null && player.getInventory().add(bag.copy());
            Prototype1201.LOGGER.info("backup drive: {} entries sealed, colour = {}, host cell {}, "
                            + "handed to the player = {}",
                    merged.size(), nameColour == 0 ? "plain" : Integer.toHexString(nameColour), anchor,
                    handed);
            if (handed) {
                if (player != null) {
                    say(player, Component.translatable("card.neoecoprototype1201.expansion.bagged",
                            merged.size()));
                }
                return;
            }
            var drop = new ItemEntity(level, anchor.getX() + 0.5D, anchor.getY() + 0.5D,
                    anchor.getZ() + 0.5D, bag);
            drop.setNoPickUpDelay();
            drop.lifespan = Integer.MAX_VALUE;
            level.addFreshEntity(drop);
            if (player != null) {
                say(player, Component.translatable("card.neoecoprototype1201.expansion.bagged_dropped",
                        merged.size()));
            }
        }

        private void handShell(ServerLevel level, BlockPos anchor) {
            var shell = new ItemStack(Registration.MIGRATION_DRIVE_EMPTY.get());
            if (player != null && player.getInventory().add(shell.copy())) {
                return;
            }
            var drop = new ItemEntity(level, anchor.getX() + 0.5D, anchor.getY() + 0.5D,
                    anchor.getZ() + 0.5D, shell);
            drop.setNoPickUpDelay();
            drop.lifespan = Integer.MAX_VALUE;
            level.addFreshEntity(drop);
            if (player != null) {
                say(player, "card.neoecoprototype1201.expansion.bagged_dropped");
            }
        }
    }

    private MultiBlockPlacementPlan preview(MultiBlockBuildController.Host host, Level level, BlockPos pos,
                                            MultiBlockDefinition definition, int length) {
        return MultiBlockPlacementService.preview(level, pos, level.getBlockState(pos), definition,
                length, builtMirrored(level.getBlockState(pos), host.isMirrorBuild()));
    }

    /**
     * The hand this machine was actually built in, which is not the question
     * {@code Host.isMirrorBuild()} answers.
     *
     * <p>eco writes that flag from the panel's mirror toggle and nowhere else - no save, no load, no
     * formation - so a machine built mirrored and later reloaded reports "not mirrored" while standing
     * mirrored. A plan generated on that answer puts every cell on the wrong side, and the card then
     * reads the machine's own casing as an intruder. Formation is the one that knows: it stores the
     * answer in the host block's state, which is what survives a reload. Read by property name because
     * each family declares its own {@code mirrored} (eco's computation and crafting hosts, our storage
     * controller), and a block without one falls back to the panel's choice.</p>
     */
    private static boolean builtMirrored(BlockState hostState, boolean panelChoice) {
        var property = hostState.getBlock().getStateDefinition().getProperty("mirrored");
        return property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty mirrored
                ? hostState.getValue(mirrored) : panelChoice;
    }

    private static Map<BlockPos, WorldPlannedBlock> plannedByPosition(MultiBlockPlacementPlan plan) {
        Map<BlockPos, WorldPlannedBlock> planned = new LinkedHashMap<>();
        for (WorldPlannedBlock block : plan.getAllBlocks()) {
            planned.put(block.worldPos(), block);
        }
        return planned;
    }

    /** eco's own merge is private, and an unmerged bill would charge the same item twice. */
    private static void mergeItem(List<RequiredItem> bill, ItemStack stack) {
        for (int i = 0; i < bill.size(); i++) {
            RequiredItem entry = bill.get(i);
            if (ItemStack.isSameItemSameTags(entry.stack(), stack)) {
                bill.set(i, entry.grow(stack.getCount()));
                return;
            }
        }
        bill.add(new RequiredItem(stack.copy(), stack.getCount()));
    }

    private void reportBlocked(ServerPlayer player, BlockPos where) {
        say(player, Component.translatable("card.neoecoprototype1201.expansion.blocked", where.getX(),
                where.getY(), where.getZ()));
    }

    /**
     * The bill minus what the planner counted as reused. Only the entries still unaffordable would be
     * worth showing, and {@code hasRequiredItems} does not say which those are, so this reports the
     * full bill when the player is short - the honest reading of "you cannot pay for this" without a
     * screen to itemise it against their inventory.
     */
    private Component shortfall(List<RequiredItem> required) {
        StringBuilder text = new StringBuilder();
        int shown = Math.min(required.size(), MAX_REPORTED_ITEMS);
        for (int i = 0; i < shown; i++) {
            RequiredItem item = required.get(i);
            if (i > 0) {
                text.append("，");
            }
            text.append(item.stack().getHoverName().getString()).append(" ×").append(item.count());
        }
        if (required.size() > shown) {
            text.append(" …");
        }
        return Component.literal(text.toString());
    }

    private void rebuildHost(ServerLevel level, BlockPos pos) {
        // The anchor cell was replaced, so eco's host block entity went with it and the machine has to
        // be re-formed through whichever block entity stands there now.
        if (level.getBlockEntity(pos) instanceof MultiBlockBuildController.Host fresh) {
            fresh.rebuildAfterBuild();
        }
    }

    /**
     * Places the new host block when a build stopped part-way through. The old one is already back in
     * the player's inventory, so the machine is left with a higher tier's host on a lower tier's
     * frame - which will not form - rather than with a hole in it.
     */
    private void finishAnchor(ServerLevel level, BlockPos pos, BlockState anchor, ServerPlayer player) {
        level.setBlock(pos, anchor, Block.UPDATE_ALL);
        rebuildHost(level, pos);
    }

    /** The new block wearing the old block's orientation, except for what formation writes itself. */
    private static BlockState carryOver(BlockState from, BlockState to) {
        for (Property<?> property : from.getProperties()) {
            if (!FORMED_PROPERTY.equals(property.getName())) {
                to = copyProperty(to, from, property);
            }
        }
        return to;
    }

    private static <T extends Comparable<T>> BlockState copyProperty(BlockState to, BlockState from,
                                                                     Property<T> property) {
        if (!to.hasProperty(property)) {
            return to;
        }
        T value = from.getValue(property);
        return to.setValue(property, value);
    }

    private static void say(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    private static void say(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }
}
