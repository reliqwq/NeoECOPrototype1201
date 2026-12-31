package cn.dancingsnow.neoecoprototype1201.event;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig;
import cn.dancingsnow.neoecoprototype1201.items.WirelessLinkCardItem;
import cn.dancingsnow.neoecoae.util.ServerTaskUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

/**
 * Wireless edges between two network devices that are nowhere near each other.
 *
 * <p>The whole idea rests on one public AE2 call, {@link GridHelper#createConnection}: it puts an edge
 * between two nodes that share no space, which is a cable that costs zero blocks and zero cable length in
 * the pathfinding graph. Everything here is the bookkeeping that call does not come with - who remembers
 * the pair, who is allowed to build the edge, and what happens when one of the two ends goes to sleep.</p>
 *
 * <p>Ported from the 1.21.1 line, where the records lived in a NeoForge level attachment. 1.20.1 has no
 * attachment system, so the same {@link Data} hangs off a per-dimension {@link SavedData} instead - the
 * ownership model is unchanged: one copy per record, kept by the dimension the first endpoint lives in,
 * saved into the level's own data folder rather than any static table.</p>
 *
 * <p><b>The 1.21.1 line's subsystem channel module and communication core are not ported here.</b> They
 * were the range booster and the long-range device of that family, and their UI rides LDLib2, which does
 * not exist on 1.20.1 - so every module/tower branch is gone and the config's own limits answer alone:
 * {@code wireless_max_links_per_device} edges a device may carry, {@code wireless_max_range_blocks} of
 * distance, {@code wireless_allow_cross_dimension}, and the {@code wireless_ae_per_link_per_tick} bill.
 * There is no channel price invented here: what a link consumes is whatever AE2 decides to give the
 * machines at its two ends, and the card reports that.</p>
 */
public final class WirelessLinks {

    /**
     * The timed pass is only a fallback - the moments a link actually has to be re-established are the
     * player's click (handled synchronously) and a chunk waking up (handled by {@code ChunkEvent.Load}).
     * Nothing else needs it, so it is deliberately slow: five seconds between sweeps, and each sweep walks
     * only the links this dimension signed up for.
     */
    private static final int SWEEP_TICKS = 100;

    /**
     * How long to wait before asking AE2 for the same edge a second time. One accepted
     * {@code createConnection} costs two grid propagations plus a repath of the merged network, so a pair
     * that keeps dropping its edge must not be rebuilt on every pass.
     */
    private static final int REBUILD_COOLDOWN_TICKS = 100;

    /** Consecutive refusals before we stop asking and say so once, instead of filling the log forever. */
    private static final int MAX_REBUILD_ATTEMPTS = 5;

    /** AE2 builds a placed block's node on its first tick; retry queued auto-connect for up to this long. */
    private static final int AUTO_CONNECT_WAIT_TICKS = 20;

    /** How long a chunk wake keeps the pass running every tick (AE2 builds nodes on a block's first tick). */
    private static final int WAKE_BURST_TICKS = 20;

    private static final String DATA_NAME = "neoecoprototype1201_wireless_links";
    private static final String TAG_LINKS = "links";
    private static final String TAG_A = "a";
    private static final String TAG_B = "b";
    private static final String TAG_DIM = "dim";
    private static final String TAG_POS = "pos";
    private static final String TAG_GROUP = "group";

    private WirelessLinks() {
    }

    private record PendingAutoConnect(java.util.UUID playerId, GlobalPos marked, int slot, String group,
                                      long expiresAt) {
    }

    /**
     * A pair of devices joined without a cable. The two ends are sorted on the way in, because one edge
     * has to have exactly one identity: {@link GridHelper#createConnection} called twice for the same two
     * nodes puts two edges in the graph, and nothing downstream would ever notice.
     */
    public record Link(GlobalPos a, GlobalPos b) {

        public static Link of(GlobalPos x, GlobalPos y) {
            return compare(x, y) <= 0 ? new Link(x, y) : new Link(y, x);
        }

        public boolean touches(GlobalPos p) {
            return a.equals(p) || b.equals(p);
        }

        public GlobalPos other(GlobalPos p) {
            return a.equals(p) ? b : a;
        }

        /** One copy per record, kept by the dimension the first endpoint lives in. */
        public ResourceKey<Level> ownerDimension() {
            return a.dimension();
        }
    }

    public static String normalizeGroup(@Nullable String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.codePoints().filter(codePoint -> !Character.isISOControl(codePoint))
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString().trim();
        int count = normalized.codePointCount(0, normalized.length());
        if (count > 32) {
            normalized = normalized.substring(0, normalized.offsetByCodePoints(0, 32));
        }
        return normalized;
    }

    public record LinkSummary(String group, GlobalPos a, GlobalPos b, boolean live) {
    }

    private static int compare(GlobalPos x, GlobalPos y) {
        int byDimension = x.dimension().location().compareTo(y.dimension().location());
        return byDimension != 0 ? byDimension : Long.compare(x.pos().asLong(), y.pos().asLong());
    }

    /** What a sweep pass can say about one endpoint without loading anything. */
    private enum Presence {
        /** The device is awake and answers as a node host. */
        AWAKE,
        /** Its chunk, or its whole dimension, is asleep. Nothing can be concluded. */
        ASLEEP,
        /** Its chunk is loaded and there is no network device there: the block was taken away. */
        GONE
    }

    private record EndpointSnapshot(Presence presence, @Nullable IGridNode node) {
    }

    /** The persisted half is the list of pairs; edges are ours only while both ends are up. */
    public static final class Data {
        final List<Link> links = new ArrayList<>();
        final Map<Link, String> groups = new HashMap<>();
        final Map<Link, IGridConnection> edges = new HashMap<>();
        /** Reverse view: one read finds the links on this square without scanning all links. */
        final Map<GlobalPos, Set<Link>> linksByEndpoint = new HashMap<>();
        /** Per-pair bookkeeping for the rebuild throttle; none of it is persisted. */
        final Map<Link, Long> lastAttemptTick = new HashMap<>();
        final Map<Link, Integer> rebuildFailures = new HashMap<>();
        final Set<Link> givenUp = new HashSet<>();
        /** Links whose chunk just woke, and the game time their wake expires. Not persisted. */
        final Map<Link, Long> urgentUntil = new HashMap<>();
        /**
         * Links whose merge still has to be confirmed against AE2's own verdict, and the game time that
         * confirmation is due. Armed by a successful bind, cleared by {@link #tendVerifies}. Not persisted.
         */
        final Map<Link, Long> verifyUntil = new HashMap<>();
        /** A player placed a device while a marked card was in the hotbar; transient per-level state. */
        final Map<BlockPos, PendingAutoConnect> pendingAutoConnect = new HashMap<>();
        /** What the last timed pass charged for the links this dimension owns. Not persisted. */
        Bill lastBill = Bill.NONE;

        public List<Link> links() {
            return List.copyOf(links);
        }

        public String group(Link link) {
            return groups.getOrDefault(link, "");
        }

        public boolean record(Link link, String groupName) {
            if (!links.add(link)) {
                return false;
            }
            linksByEndpoint.computeIfAbsent(link.a(), ignored -> new HashSet<>()).add(link);
            linksByEndpoint.computeIfAbsent(link.b(), ignored -> new HashSet<>()).add(link);
            setGroup(link, groupName);
            return true;
        }

        /** Names an existing pair, or takes it out of its group when the name is empty. */
        public void setGroup(Link link, String groupName) {
            String group = normalizeGroup(groupName);
            if (group.isEmpty()) {
                groups.remove(link);
            } else {
                groups.put(link, group);
            }
        }

        public int linksInGroup(String groupName) {
            String group = normalizeGroup(groupName);
            int count = 0;
            for (Link link : links) {
                if (group.equals(group(link))) {
                    count++;
                }
            }
            return count;
        }

        public List<Link> removeGroup(String groupName) {
            String group = normalizeGroup(groupName);
            List<Link> removed = new ArrayList<>();
            for (Iterator<Link> it = links.iterator(); it.hasNext(); ) {
                Link link = it.next();
                if (!group.equals(group(link))) {
                    continue;
                }
                removed.add(link);
                drop(link);
                it.remove();
            }
            return List.copyOf(removed);
        }

        int linksAt(GlobalPos endpoint) {
            int count = 0;
            for (Link link : links) {
                if (link.touches(endpoint)) {
                    count++;
                }
            }
            return count;
        }

        /** Forgets everything we believed about one pair, record included. */
        void drop(Link link) {
            groups.remove(link);
            edges.remove(link);
            lastAttemptTick.remove(link);
            rebuildFailures.remove(link);
            givenUp.remove(link);
            urgentUntil.remove(link);
            removeEndpointLink(link.a(), link);
            removeEndpointLink(link.b(), link);
        }

        private void removeEndpointLink(GlobalPos endpoint, Link link) {
            Set<Link> at = linksByEndpoint.get(endpoint);
            if (at != null && at.remove(link) && at.isEmpty()) {
                linksByEndpoint.remove(endpoint);
            }
        }
    }

    /** The SavedData wrapper: 1.20.1 keeps per-level data in {@code DimensionDataStorage}. */
    public static final class Store extends SavedData {
        public final Data data = new Data();

        public Store() {
        }

        public static Store load(CompoundTag tag) {
            Store store = new Store();
            for (Tag entry : tag.getList(TAG_LINKS, Tag.TAG_COMPOUND)) {
                if (entry instanceof CompoundTag pair) {
                    GlobalPos a = readEndpoint(pair.getCompound(TAG_A));
                    GlobalPos b = readEndpoint(pair.getCompound(TAG_B));
                    if (a != null && b != null && !a.equals(b)) {
                        store.data.record(Link.of(a, b), pair.getString(TAG_GROUP));
                    }
                }
            }
            return store;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Link link : data.links) {
                CompoundTag pair = new CompoundTag();
                pair.put(TAG_A, writeEndpoint(link.a()));
                pair.put(TAG_B, writeEndpoint(link.b()));
                String group = data.group(link);
                if (!group.isEmpty()) {
                    pair.putString(TAG_GROUP, group);
                }
                list.add(pair);
            }
            tag.put(TAG_LINKS, list);
            return tag;
        }
    }

    private static CompoundTag writeEndpoint(GlobalPos at) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_DIM, at.dimension().location().toString());
        tag.putLong(TAG_POS, at.pos().asLong());
        return tag;
    }

    private static GlobalPos readEndpoint(CompoundTag tag) {
        String dimension = tag.getString(TAG_DIM);
        if (dimension.isEmpty()) {
            return null;
        }
        // A corrupted save must drop the pair, not throw while the level data is being read.
        var location = ResourceLocation.tryParse(dimension);
        if (location == null) {
            return null;
        }
        return GlobalPos.of(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, location),
                BlockPos.of(tag.getLong(TAG_POS)));
    }

    /** The dimension's record holder, created on first use. Same thread rules as the attachment it replaced. */
    @Nullable
    static Data dataOf(ServerLevel level) {
        // 1.20.1 order: the loader first, the fresh-instance supplier second.
        Store store = level.getDataStorage().computeIfAbsent(Store::load, Store::new, DATA_NAME);
        return store == null ? null : store.data;
    }

    @Nullable
    private static Data dataIfPresent(ServerLevel level) {
        Store store = level.getDataStorage().get(Store::load, DATA_NAME);
        return store == null ? null : store.data;
    }

    // ==================== what the card asks for ====================

    /** True when the block at that position is something AE2 would run a network through. */
    public static boolean isDevice(ServerLevel acting, GlobalPos at) {
        return presence(acting, at) == Presence.AWAKE;
    }

    /**
     * True only when the square is loaded and demonstrably holds no network device. Deliberately narrower
     * than "not a device": an asleep chunk or an unloaded dimension answers false here, because a card may
     * not lose its mark just because nobody has looked at that dimension today.
     */
    public static boolean endpointIsGone(ServerLevel acting, GlobalPos at) {
        return presence(acting, at) == Presence.GONE;
    }

    /**
     * An outcome of a wireless gesture. Only the few lines a player is meant to read carry a {@code langKey};
     * every other outcome is an internal diagnostic whose {@code english} sentence stays available to tests
     * and to whoever reads this source, without shipping a translation key or adding a line to the server log.
     */
    public record Reply(@Nullable String langKey, Object[] args, String english, boolean refusal) {

        /** A player-facing outcome: the key is {@code gui.neoecoprototype1201.wireless_link.<name>}. */
        public static Reply of(String name, String english, Object... args) {
            return of(name, false, english, args);
        }

        public static Reply of(String name, boolean refusal, String english, Object... args) {
            return new Reply("gui.neoecoprototype1201.wireless_link." + name, args, english, refusal);
        }

        /** The one screen line for a link that did not happen, whatever internal gate refused it. */
        public static Reply linkFailed() {
            return Reply.of("link_failed", true, "wireless link failed - check the network nodes");
        }

        /** An internal gate reason: diagnostic only, never rendered to a client. */
        public static Reply diagnostic(String english, boolean refusal) {
            return new Reply(null, new Object[0], english, refusal);
        }

        /** The component the card sends: the key unrendered, so the client writes it in its own language. */
        public net.minecraft.network.chat.MutableComponent asComponent() {
            if (langKey == null) {
                throw new IllegalStateException("diagnostic reply has no player text: " + english);
            }
            return Component.translatable(langKey, args);
        }

        public boolean isRefusal() {
            return refusal;
        }
    }

    /**
     * Puts a pair into the record and tries the edge right away, so the player gets the reading in the same
     * click that made the link.
     */
    public static Reply bindReply(ServerLevel acting, GlobalPos from, GlobalPos to, String groupName) {
        String group = normalizeGroup(groupName);
        if (from.equals(to)) {
            return Reply.diagnostic("cannot link a device to itself", true);
        }
        int maxLinks = NeoECOPrototypeServerConfig.WIRELESS_MAX_LINKS_PER_DEVICE.get();
        boolean sameWorld = from.dimension().equals(to.dimension());
        if (!sameWorld && !NeoECOPrototypeServerConfig.WIRELESS_ALLOW_CROSS_DIMENSION.get()) {
            return Reply.diagnostic("cross-dimension links are off in this world's config", true);
        }
        int rangeBlocks = NeoECOPrototypeServerConfig.WIRELESS_MAX_RANGE_BLOCKS.get();
        if (rangeBlocks > 0 && sameWorld) {
            long dx = from.pos().getX() - to.pos().getX();
            long dy = from.pos().getY() - to.pos().getY();
            long dz = from.pos().getZ() - to.pos().getZ();
            long apart = Math.round(Math.sqrt((double) (dx * dx + dy * dy + dz * dz)));
            if (apart > rangeBlocks) {
                return Reply.diagnostic("these two are more than " + apart + " blocks apart", true);
            }
        }
        Link link = Link.of(from, to);
        ServerLevel owner = levelOf(acting, link.ownerDimension());
        if (owner == null) {
            return Reply.diagnostic("the dimension that would own this link is not loaded", true);
        }
        Data data = dataOf(owner);
        if (data == null) {
            return Reply.diagnostic("the dimension that would own this link is not readable", true);
        }
        if (data.links.contains(link)) {
            return Reply.diagnostic("already linked " + describeLabelled(acting, link), false);
        }
        if (!presenceIsAwake(owner, link.a()) || !presenceIsAwake(owner, link.b())) {
            GlobalPos dead = presence(owner, link.a()) == Presence.AWAKE ? link.b() : link.a();
            return Reply.diagnostic("that is not a network device: " + labelText(acting, dead), true);
        }
        int onA = linksAtEverywhere(owner, link.a());
        if (maxLinks > 0 && onA >= maxLinks) {
            return atLimitReply(onA, maxLinks);
        }
        int onB = linksAtEverywhere(owner, link.b());
        if (maxLinks > 0 && onB >= maxLinks) {
            return atLimitReply(onB, maxLinks);
        }
        IGridNode a = node(owner, link.a());
        IGridNode b = node(owner, link.b());
        if (a == null || b == null) {
            // Measured in the client: a block answers as a device the moment it is placed (that is what
            // let the card mark it), while AE2 only builds the node when that block first ticks - so this
            // is the one refusal worth saying how to get past.
            return noNodeYet(acting, a == null ? link.a() : link.b());
        }
        if (physicallyWiredTogether(a, b)) {
            return Reply.diagnostic("those two are already wired together with blocks", true);
        }
        if (a.getGrid() == b.getGrid()) {
            int nodes = gridNodes(a.getGrid());
            return Reply.diagnostic("those two are already on one network of " + nodes + " nodes", false);
        }
        // This pre-check is intentionally limited to two controllerless networks. AE2's own controller
        // validator follows physical controller-block connectivity; a virtual edge does not turn two separate
        // controller structures into one controller group. The remaining all-or-nothing case is
        // controllerless ad-hoc capacity.
        Starvation risk = starvationRisk(a, b);
        if (risk != null) {
            return Reply.diagnostic("the joined network needs " + risk.demand()
                    + " channels and the smaller ad-hoc ceiling is " + risk.fits()
                    + " - put an AE2 controller in one of them", true);
        }
        Full fullA = fullLanding(a);
        if (fullA != null) {
            return Reply.diagnostic("that square is full (" + fullA.used() + " of the " + fullA.max()
                    + " channels it can carry)", true);
        }
        Full fullB = fullLanding(b);
        if (fullB != null) {
            return Reply.diagnostic("that square is full (" + fullB.used() + " of the " + fullB.max()
                    + " channels it can carry)", true);
        }
        data.record(link, group);
        // SavedData marks itself dirty on writes through the store; the record above is plain fields on the
        // shared Data, so setDirty() here keeps the pair in the next save even without one.
        storeOf(owner).ifPresent(SavedData::setDirty);
        EdgeResult result = ensureEdge(owner, data, link, a, b);
        if (result.edge() != null) {
            data.verifyUntil.put(link, owner.getGameTime() + MERGE_VERIFY_TICKS);
            return Reply.diagnostic("linked " + describeLabelled(acting, link) + " ("
                            + readings(result.edge(), result.a(), result.b()) + ")",
                    false);
        }
        if (result.missingNode() != null) {
            return Reply.diagnostic("recorded, but that square has no network node yet", false);
        }
        return Reply.diagnostic("recorded, but no edge was made (see log)", false);
    }

    /** The shared at-limit answer; the sentence names the ceiling the config set. */
    private static Reply atLimitReply(int on, int cap) {
        return Reply.diagnostic("this device is at its link limit (" + on + " of " + cap
                + ") - wireless_max_links_per_device", true);
    }

    private static java.util.Optional<Store> storeOf(ServerLevel level) {
        Store store = level.getDataStorage().get(Store::load, DATA_NAME);
        return java.util.Optional.ofNullable(store);
    }

    /**
     * True when that position holds an AE2 controller - the block whose tap moves the network's channel
     * mode. Deliberately only the block question: whether that controller is part of a group AE2 actually
     * accepts is answered by {@link #controllerState}.
     */
    public static boolean isController(ServerLevel acting, GlobalPos at) {
        if (!at.dimension().equals(acting.dimension()) || !chunkIsHere(acting, at)) {
            return false;
        }
        return acting.getBlockState(at.pos()).getBlock()
                == appeng.core.definitions.AEBlocks.CONTROLLER.block();
    }

    /**
     * Tapping a controller pushes that network one AE2 channel mode up - DEFAULT to X2, X2 to X3, X3 to X4 -
     * and stops there. This is the whole content of the controller tap: every tap moves one step, so the
     * card has no purchase, no credit and nothing to re-read about a previous tap.
     *
     * <p>Never down. The card cannot tell a mode we forced from one the player set in {@code ae2-common.toml}
     * - {@code channelModeLocked} is private and the public reader returns the effective value - so lowering
     * would silently overwrite somebody's config. And {@code INFINITE} is deliberately unreachable here: it
     * answers {@code Integer.MAX_VALUE} for every node, which does not raise a channel budget, it deletes the
     * concept.</p>
     */
    public static Reply raiseModeReply(ServerLevel acting, GlobalPos at) {
        ServerLevel owner = levelOf(acting, at.dimension());
        if (owner == null) {
            return Reply.diagnostic("that dimension is not loaded", true);
        }
        var node = node(owner, at);
        if (node == null || node.getGrid() == null) {
            return Reply.diagnostic(labelText(acting, at)
                    + " is not on a network yet, so there is no channel mode to raise", true);
        }
        var pathing = node.getGrid().getService(appeng.api.networking.pathing.IPathingService.class);
        if (!(pathing instanceof appeng.me.service.PathingService service)) {
            return Reply.diagnostic("AE2 no longer hands a pathing service this can set ("
                    + pathing + "), so the card cannot raise a mode", true);
        }
        var current = service.getChannelMode();
        appeng.api.networking.pathing.ChannelMode next;
        switch (current) {
            case DEFAULT -> next = appeng.api.networking.pathing.ChannelMode.X2;
            case X2 -> next = appeng.api.networking.pathing.ChannelMode.X3;
            case X3 -> next = appeng.api.networking.pathing.ChannelMode.X4;
            default -> next = null;
        }
        if (next == null) {
            return Reply.diagnostic("already at " + current.name()
                    + ", the highest mode this card offers", true);
        }
        service.setForcedChannelMode(next);
        return Reply.diagnostic("raised this network to " + next.name() + ": a device without dense"
                + " capacity now takes " + 8 * next.getCableCapacityFactor() + " channels per face (8 x "
                + next.getCableCapacityFactor() + ")", false);
    }

    /** AE2's controller verdict for a position's network, spelled out because the card has to say it back. */
    public static String controllerState(ServerLevel acting, GlobalPos at) {
        var node = node(acting, at);
        return node == null ? "no network node there" : controllerStateOf(node.getGrid());
    }

    private static String controllerStateOf(IGrid grid) {
        var pathing = grid == null ? null : grid.getPathingService();
        return pathing == null ? "unreadable pathing service" : String.valueOf(pathing.getControllerState());
    }

    /** How many nodes AE2 counts as belonging to that network - "how big is the thing that already joins them". */
    private static int gridNodes(IGrid grid) {
        int nodes = 0;
        for (var unused : grid.getNodes()) {
            nodes++;
        }
        return nodes;
    }

    /** Whether that network can power anything at all - a different question from channels. */
    private static String powerWords(IGrid grid) {
        var energy = grid == null ? null
                : grid.getService(appeng.api.networking.energy.IEnergyService.class);
        return energy == null ? "" : " powered=" + energy.isNetworkPowered();
    }

    /**
     * What AE2's controllerless ("ad-hoc") rules say about a network, in the two numbers a player can act on:
     * the ceiling ({@code ChannelMode.adHocNetworkChannels} - DEFAULT 8, X2 16, X3 24, X4 32) and how many
     * nodes the network holds, because X4 buys only 32 slots and a network that size needs a controller.
     */
    private static String adHocWords(IGrid grid) {
        var pathing = grid == null ? null : grid.getPathingService();
        if (pathing == null || pathing.getControllerState()
                != appeng.api.networking.pathing.ControllerState.NO_CONTROLLER) {
            return "";
        }
        var words = " adHocLimit=" + pathing.getChannelMode().getAdHocNetworkChannels()
                + " (this network holds " + gridNodes(grid) + " nodes)";
        if (pathing instanceof appeng.me.service.PathingService service
                && service.getAdHocNetworkError() != null) {
            words += " adHocError=" + service.getAdHocNetworkError().name()
                    + " - AE2 has given this whole network zero channels, so every device on it reads"
                    + " offline: this network has no controller, so the card's raise gesture has nothing to"
                    + " tap - put an AE2 controller into it and this cap goes away entirely";
        }
        return words;
    }

    /**
     * Drops every link at one endpoint. The record may be filed under the other endpoint's dimension, so
     * every awake dimension is asked - cheap here, because this only ever runs on a click.
     */
    public static Reply unlinkReply(ServerLevel acting, GlobalPos endpoint) {
        int dropped = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data == null) {
                continue;
            }
            for (Iterator<Link> it = data.links.iterator(); it.hasNext(); ) {
                Link link = it.next();
                if (!link.touches(endpoint)) {
                    continue;
                }
                // Only destroy an edge we can still prove is the one between these two nodes: the first
                // thing appeng.me.GridConnection#destroy() does is ask sideA for its grid, and a node that
                // already left the world answers null.
                IGridConnection held = data.edges.get(link);
                boolean provable = isStillBetween(level, held, link);
                Prototype1201.LOGGER.info("wireless link: unlink {} held={} provable={} (a)={} (b)={}",
                        describe(link), held != null, provable, node(level, link.a()) != null,
                        node(level, link.b()) != null);
                if (provable) {
                    held.destroy();
                }
                data.drop(link);
                it.remove();
                dropped++;
            }
            storeOf(level).ifPresent(SavedData::setDirty);
        }
        Prototype1201.LOGGER.info("wireless link: unbind {} dropped={} link(s)", describe(endpoint), dropped);
        long left = remainingChannels(acting, endpoint);
        return dropped == 0
                ? Reply.of("carries_none", "no wireless link here, " + left + " channels left", left)
                : Reply.of("dropped", "wireless link removed, " + left + " channels left", left);
    }

    /** The newest recorded links first; the serialized list preserves the same append order after reload. */
    public static List<Link> mostRecent(Data data, int limit) {
        int first = Math.max(0, data.links.size() - Math.max(0, limit));
        List<Link> newest = new ArrayList<>(data.links.subList(first, data.links.size()));
        java.util.Collections.reverse(newest);
        return List.copyOf(newest);
    }

    /** Removes the newest recorded links owned by this dimension, preserving the older insertion order. */
    public static int unlinkMostRecent(ServerLevel acting, int limit) {
        if (limit <= 0) {
            return 0;
        }
        Data data = dataOf(acting);
        if (data == null) {
            return 0;
        }
        List<Link> newest = mostRecent(data, limit);
        for (Link link : newest) {
            IGridConnection held = data.edges.get(link);
            if (isStillBetween(acting, held, link)) {
                held.destroy();
            }
            data.drop(link);
            data.links.remove(link);
        }
        Prototype1201.LOGGER.info("wireless link: cleared {} most recent link(s) in {}",
                newest.size(), acting.dimension().location());
        return newest.size();
    }

    /** Drops one exact pair, leaving every other link on either endpoint alone. */
    public static Reply unlinkLinkReply(ServerLevel acting, GlobalPos endpointA, GlobalPos endpointB) {
        Link requested = Link.of(endpointA, endpointB);
        for (ServerLevel owner : acting.getServer().getAllLevels()) {
            if (!owner.dimension().equals(requested.ownerDimension())) {
                continue;
            }
            Data data = dataIfPresent(owner);
            if (data == null || !data.links.contains(requested)) {
                continue;
            }
            IGridConnection held = data.edges.get(requested);
            boolean provable = isStillBetween(owner, held, requested);
            if (provable) {
                held.destroy();
            }
            data.drop(requested);
            data.links.remove(requested);
            Prototype1201.LOGGER.info("wireless link: unlink exact {} held={} provable={}",
                    describe(requested), held != null, provable);
            long left = remainingChannels(acting, endpointA);
            return Reply.of("dropped", "wireless link removed, " + left + " channels left", left);
        }
        long left = remainingChannels(acting, endpointA);
        return Reply.of("carries_none", "no wireless link here, " + left + " channels left", left);
    }

    /** Drops every link at one endpoint and answers in English - what the log and the guards read. */
    public static String unlink(ServerLevel acting, GlobalPos endpoint) {
        return unlinkReply(acting, endpoint).english();
    }

    /**
     * How many wireless edges one device is in. A record is filed under the dimension its first endpoint
     * lives in, so a device whose neighbours are spread across dimensions is only counted correctly by
     * asking every awake dimension - which is affordable because this runs on a click, not on a tick.
     */
    public static int linksAtEverywhere(ServerLevel acting, GlobalPos endpoint) {
        int count = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data != null) {
                count += data.linksAt(endpoint);
            }
        }
        return count;
    }

    /** Puts every link that touches {@code endpoint} (or all links, for a null endpoint) into one group. */
    public static int assignGroup(ServerLevel acting, @Nullable GlobalPos endpoint, String groupName) {
        String group = normalizeGroup(groupName);
        int moved = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data == null) {
                continue;
            }
            for (Link link : data.links()) {
                if (endpoint != null && !link.touches(endpoint)) {
                    continue;
                }
                if (!group.equals(data.group(link))) {
                    data.setGroup(link, group);
                    moved++;
                }
            }
            if (moved > 0) {
                storeOf(level).ifPresent(SavedData::setDirty);
            }
        }
        return moved;
    }

    /** Recorded links touching one square. */
    public static List<LinkSummary> linksTouching(ServerLevel acting, GlobalPos endpoint) {
        List<LinkSummary> rows = new ArrayList<>();
        for (ServerLevel owner : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(owner);
            if (data == null) {
                continue;
            }
            for (Link link : data.linksByEndpoint.getOrDefault(endpoint, Set.of())) {
                rows.add(new LinkSummary(data.group(link), link.a(), link.b(),
                        isStillBetween(owner, data.edges.get(link), link)));
            }
        }
        return List.copyOf(rows);
    }

    public static List<LinkSummary> groupOverview(ServerLevel acting) {
        List<LinkSummary> rows = new ArrayList<>();
        for (ServerLevel owner : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(owner);
            if (data == null) {
                continue;
            }
            for (Link link : data.links) {
                rows.add(new LinkSummary(data.group(link), link.a(), link.b(),
                        isStillBetween(owner, data.edges.get(link), link)));
            }
        }
        rows.sort(java.util.Comparator
                .comparing((LinkSummary row) -> groupLabel(row.group()), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(row -> describe(row.a()) + describe(row.b()), String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(rows);
    }

    /** Drops only links in a group that touch one endpoint, leaving same-named groups elsewhere alone. */
    public static Reply unlinkGroupAtEndpointReply(ServerLevel acting, GlobalPos endpoint, String groupName) {
        String group = normalizeGroup(groupName);
        if (group.isEmpty()) {
            return Reply.diagnostic("enter a group name before unlinking it", true);
        }
        int removed = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data == null) {
                continue;
            }
            List<Link> matches = data.links.stream()
                    .filter(link -> link.touches(endpoint) && group.equals(data.group(link)))
                    .toList();
            for (Link link : matches) {
                IGridConnection held = data.edges.get(link);
                if (isStillBetween(level, held, link)) {
                    held.destroy();
                }
                data.drop(link);
                data.links.remove(link);
                removed++;
            }
            if (removed > 0) {
                storeOf(level).ifPresent(SavedData::setDirty);
            }
        }
        Prototype1201.LOGGER.info("wireless link: group unlink '{}' at {} removed={} link(s)",
                groupLabel(group), describe(endpoint), removed);
        return removed == 0
                ? Reply.diagnostic("wireless group '" + groupLabel(group)
                        + "' has no links at " + labelText(acting, endpoint), true)
                : Reply.diagnostic("wireless group '" + groupLabel(group) + "' removed "
                        + removed + " link(s) at " + labelText(acting, endpoint), false);
    }

    public static Reply unlinkGroupReply(ServerLevel acting, String groupName) {
        String group = normalizeGroup(groupName);
        if (group.isEmpty()) {
            return Reply.diagnostic("enter a named group before unlinking it", true);
        }
        int removed = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data == null) {
                continue;
            }
            List<Link> grouped = data.links().stream().filter(link -> group.equals(data.group(link))).toList();
            for (Link link : grouped) {
                IGridConnection held = data.edges.get(link);
                if (isStillBetween(level, held, link)) {
                    held.destroy();
                }
            }
            removed += data.removeGroup(group).size();
            if (removed > 0) {
                storeOf(level).ifPresent(SavedData::setDirty);
            }
        }
        Prototype1201.LOGGER.info("wireless link: group unlink '{}' removed={} link(s)", groupLabel(group), removed);
        return removed == 0
                ? Reply.diagnostic("wireless group '" + groupLabel(group) + "' has no links", true)
                : Reply.diagnostic("wireless group '" + groupLabel(group) + "' removed " + removed
                        + " link(s)", false);
    }

    public static String groupLabel(String groupName) {
        String group = normalizeGroup(groupName);
        return group.isEmpty() ? "(ungrouped)" : group;
    }

    /** The one-line reading the card's marking reply carries, spelled the way tests read it. */
    public static String status(ServerLevel acting, GlobalPos endpoint) {
        var node = node(acting, endpoint);
        return describe(endpoint) + " block=" + blockId(acting, endpoint)
                + " wirelessLinks=" + linksAtEverywhere(acting, endpoint)
                + " live=" + liveLinksAt(acting, endpoint)
                + " " + billWords(acting)
                + (node == null ? " (no network node there)" : " " + channelMode(node) + " controller="
                + controllerStateOf(node.getGrid()) + powerWords(node.getGrid())
                + adHocWords(node.getGrid()) + " " + faceLedger(node) + " " + toolTable(node.getGrid()));
    }

    public static long remainingChannels(ServerLevel acting, GlobalPos at) {
        var node = node(acting, at);
        if (node == null) {
            return -1;
        }
        int max = node.getMaxChannels();
        return max == Integer.MAX_VALUE
                ? Integer.MAX_VALUE
                : Math.max(0, max - node.getUsedChannels());
    }

    /** The single remaining-channel line, or the none-sentence when there is no node to ask. */
    public static Component channelsText(ServerLevel acting, GlobalPos at) {
        long left = remainingChannels(acting, at);
        if (left < 0) {
            return Component.translatable("gui.neoecoprototype1201.wireless_link.channels_none", describe(at));
        }
        return Component.translatable("gui.neoecoprototype1201.wireless_link.channels",
                left == Integer.MAX_VALUE ? "∞" : Long.toString(left));
    }

    /** The channel numbers as a plain pair, for a guard or a log line that has no component to send. */
    public static String channelsReading(ServerLevel acting, GlobalPos at) {
        var node = node(acting, at);
        return node == null
                ? describe(at) + " has no network node"
                : describe(at) + " channels " + node.getMaxChannels() + " allocated " + node.getUsedChannels();
    }

    private static String toolTable(appeng.api.networking.IGrid grid) {
        var groups = appeng.menu.me.networktool.NetworkStatus.fromGrid(grid).getGroupedMachines();
        var table = new StringBuilder("toolTable=").append(groups.size()).append(" groups [");
        for (var group : groups) {
            if (table.length() > "toolTable=0 groups [".length()) {
                table.append(", ");
            }
            table.append(group.getDisplay()).append(" x").append(group.getCount());
        }
        return table.append(']').toString();
    }

    private static String faceLedger(IGridNode node) {
        StringBuilder faces = new StringBuilder();
        for (var face : node.getInWorldConnections().entrySet()) {
            var other = face.getValue().getOtherSide(node);
            faces.append(face.getKey().name().charAt(0)).append(':')
                    .append(other == null ? "?" : other.getUsedChannels()).append('/');
        }
        if (faces.length() > 0) {
            faces.setLength(faces.length() - 1);
        }
        return "faces=[" + faces + "]";
    }

    private static String channelMode(IGridNode node) {
        var pathing = node.getGrid().getPathingService();
        return pathing == null ? "mode=?" : "mode=" + pathing.getChannelMode();
    }

    private static int liveLinksAt(ServerLevel acting, GlobalPos endpoint) {
        int live = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data == null) {
                continue;
            }
            for (Link link : data.links) {
                if (link.touches(endpoint) && isStillBetween(level, data.edges.get(link), link)) {
                    live++;
                }
            }
        }
        return live;
    }

    @Nullable
    public static IGridConnection edgeOf(ServerLevel acting, Link link) {
        ServerLevel owner = levelOf(acting, link.ownerDimension());
        if (owner == null) {
            return null;
        }
        Data data = dataIfPresent(owner);
        return data == null ? null : data.edges.get(link);
    }

    public static void forgetEdge(ServerLevel acting, Link link) {
        Data data = dataOf(acting);
        if (data != null) {
            data.edges.remove(link);
        }
    }

    /** Whether a chunk wake has handed this pair to the burst - pure in-memory, safe from any thread. */
    public static boolean isUrgent(ServerLevel acting, Link link) {
        Data data = dataIfPresent(acting);
        return data != null && data.urgentUntil.containsKey(link);
    }

    /** The recorded pair for two endpoints, in the same canonical order the store uses. */
    public static Link linkOf(GlobalPos x, GlobalPos y) {
        return Link.of(x, y);
    }

    public static boolean sweepDue(long gameTime) {
        return gameTime % SWEEP_TICKS == 0;
    }

    /** What one timed pass is worth in ticks - public because a bill has to be checkable against it. */
    public static int sweepIntervalTicks() {
        return SWEEP_TICKS;
    }

    /** Queue a placed block for one server tick, when AE2 has had a chance to build its node. */
    public static void queueAutoConnect(ServerPlayer player, ServerLevel level, BlockPos placed) {
        if (!NeoECOPrototypeServerConfig.WIRELESS_LINKS.get()) {
            return;
        }
        var mark = WirelessLinkCardItem.uniqueMarkedCard(player);
        if (mark.isEmpty()) {
            return;
        }
        Data data = dataOf(level);
        if (data == null) {
            return;
        }
        data.pendingAutoConnect.put(placed.immutable(),
                new PendingAutoConnect(player.getUUID(), mark.get().endpoint(), mark.get().slot(),
                        mark.get().group(), level.getGameTime() + AUTO_CONNECT_WAIT_TICKS));
    }

    /**
     * One tick later, pair newly placed devices with the one marked card in the player's hotbar. AE2 constructs
     * cable-bus and machine nodes on their first tick, so running this in the placement callback is too early.
     */
    public static void processAutoConnect(Level level) {
        if (!(level instanceof ServerLevel acting) || acting.isClientSide) {
            return;
        }
        Data data = dataIfPresent(acting);
        if (data == null || data.pendingAutoConnect.isEmpty()) {
            return;
        }
        long now = acting.getGameTime();
        for (var entry : List.copyOf(data.pendingAutoConnect.entrySet())) {
            BlockPos placedPos = entry.getKey();
            PendingAutoConnect pending = entry.getValue();
            if (now > pending.expiresAt()) {
                data.pendingAutoConnect.remove(placedPos);
                continue;
            }
            ServerPlayer player = acting.getServer().getPlayerList().getPlayer(pending.playerId());
            if (player == null || player.serverLevel() != acting) {
                data.pendingAutoConnect.remove(placedPos);
                continue;
            }
            if (!WirelessLinkCardItem.stillMarkedOnPlayer(player,
                    new WirelessLinkCardItem.Mark(pending.slot(), pending.marked(), pending.group()))) {
                data.pendingAutoConnect.remove(placedPos);
                continue;
            }
            GlobalPos placed = GlobalPos.of(acting.dimension(), placedPos);
            if (node(acting, placed) == null || node(acting, pending.marked()) == null) {
                continue;
            }
            data.pendingAutoConnect.remove(placedPos);
            WirelessLinks.Reply reply = bindReply(acting, pending.marked(), placed, pending.group());
            if (reply.isRefusal()) {
                player.sendSystemMessage(Reply.linkFailed().asComponent());
            }
        }
    }

    /**
     * The only thing that can put a lost edge back: these endpoints belong to other mods' block entities,
     * and we have no hook inside them. Not a scan - it walks the links this dimension already signed up
     * for, and does nothing at all when the dimension has none.
     */
    public static void sweep(Level level) {
        if (!(level instanceof ServerLevel acting) || acting.isClientSide) {
            return;
        }
        Data data = dataIfPresent(acting);
        if (data == null) {
            return;
        }
        if (sweepDue(acting.getGameTime())) {
            rebuildNow(acting);
            billNow(acting);
        } else if (!data.urgentUntil.isEmpty()) {
            tendWakes(acting, data);
        }
        if (!data.verifyUntil.isEmpty()) {
            tendVerifies(acting, data);
        }
    }

    /**
     * What one pass over this dimension's live links took out of the networks that own them.
     *
     * @param charged AE actually extracted
     * @param billed  how many live links were charged for
     * @param unpaid  how many of those could not be paid for in full
     */
    public record Bill(double charged, int billed, int unpaid) {
        static final Bill NONE = new Bill(0.0D, 0, 0);
    }

    /**
     * The energy price of a link, billed once per timed pass. This is the whole reason the feature can be
     * turned on: a wireless edge crosses no cable, so on AE2's own books a hub of them costs nothing, and
     * the config's {@code wireless_ae_per_link_per_tick} is what makes it cost something.
     * <p>The network that owns the link's first end pays - after a merge there is exactly one grid across
     * both ends, so it does not matter which end is picked and there is no second bill to avoid.
     * <p>Charged through {@code IEnergyService.extractAEPower} rather than by registering an idle draw,
     * because there is no public way to set one.
     */
    public static Bill billNow(ServerLevel acting) {
        Data data = dataIfPresent(acting);
        if (data == null) {
            return Bill.NONE;
        }
        double rate = NeoECOPrototypeServerConfig.WIRELESS_AE_PER_LINK_PER_TICK.get();
        Bill previous = data.lastBill;
        data.lastBill = bill(acting, data, rate);
        if (billIsWorthAWord(previous, data.lastBill)) {
            String line = "wireless link: {} link(s) charged in {} at {} AE/t each, {} AE taken over the"
                    + " last {} ticks, {} could not be paid{}";
            Object[] args = {data.lastBill.billed(), acting.dimension().location(), rate,
                    Math.round(data.lastBill.charged() * 1000.0D) / 1000.0D, SWEEP_TICKS,
                    data.lastBill.unpaid(), data.lastBill.unpaid() > 0
                            ? " - AE2 takes a grid offline when its store runs dry, so this is the network"
                              + " losing power rather than a link being torn down" : ""};
            if (data.lastBill.unpaid() > 0) {
                Prototype1201.LOGGER.warn(line, args);
            } else {
                Prototype1201.LOGGER.info(line, args);
            }
        }
        return data.lastBill;
    }

    /** Whether a bill deserves a line in the log: the counts moved, or the amount taken did. */
    public static boolean billIsWorthAWord(Bill previous, Bill now) {
        return now.billed() != previous.billed() || now.unpaid() != previous.unpaid()
                || Double.compare(now.charged(), previous.charged()) != 0;
    }

    private static Bill bill(ServerLevel acting, Data data, double rate) {
        if (rate <= 0.0D || data.links.isEmpty()) {
            return Bill.NONE;
        }
        double asked = rate * SWEEP_TICKS;
        double charged = 0.0D;
        int billed = 0;
        int unpaid = 0;
        for (Link link : data.links) {
            if (!isStillBetween(acting, data.edges.get(link), link)) {
                continue;
            }
            billed++;
            var node = node(acting, link.a());
            var grid = node == null ? null : node.getGrid();
            var energy = grid == null
                    ? null : grid.getService(appeng.api.networking.energy.IEnergyService.class);
            if (energy == null) {
                unpaid++;
                continue;
            }
            double got = energy.extractAEPower(asked, appeng.api.config.Actionable.MODULATE,
                    appeng.api.config.PowerMultiplier.ONE);
            charged += got;
            if (got + 1.0E-9 < asked) {
                unpaid++;
            }
        }
        return new Bill(charged, billed, unpaid);
    }

    /** The price in force and what the last pass actually collected, summed over every dimension. */
    private static String billWords(ServerLevel acting) {
        double rate = NeoECOPrototypeServerConfig.WIRELESS_AE_PER_LINK_PER_TICK.get();
        double charged = 0.0D;
        int billed = 0;
        int unpaid = 0;
        for (ServerLevel level : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(level);
            if (data == null) {
                continue;
            }
            Bill bill = data.lastBill;
            charged += bill.charged();
            billed += bill.billed();
            unpaid += bill.unpaid();
        }
        return "aePerLink=" + rate + " AE/t lastBill=" + Math.round(charged * 1000.0D) / 1000.0D
                + "AE billed=" + billed + " unpaid=" + unpaid;
    }

    /** How long after a merge to wait before trusting AE2's verdict (recompute happens on AE2's own tick). */
    private static final int MERGE_VERIFY_TICKS = 4;

    /**
     * The second half of the merge guard. {@link #starvationRisk} refuses the merges that must fail; this
     * confirms the ones it allowed against AE2's own numbers, and undoes any that end up starved.
     */
    private static void tendVerifies(ServerLevel acting, Data data) {
        long now = acting.getGameTime();
        for (Iterator<Map.Entry<Link, Long>> it = data.verifyUntil.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Link, Long> due = it.next();
            if (!data.links.contains(due.getKey())) {
                it.remove();
                continue;
            }
            if (now < due.getValue()) {
                continue;
            }
            it.remove();
            var node = node(acting, due.getKey().a());
            String verdict = starvationVerdict(node == null ? null : node.getGrid());
            if (verdict == null) {
                continue;
            }
            Prototype1201.LOGGER.warn("wireless link: undoing {} because the joined network cannot carry"
                    + " itself: {} - the pre-check said it would fit, so AE2 counts differently than we do",
                    describe(due.getKey()), verdict);
            undoLink(acting, data, due.getKey());
        }
    }

    /** Destroys one edge we can still prove is ours and forgets its record; never destroys an unprovable one. */
    private static void undoLink(ServerLevel acting, Data data, Link link) {
        var held = data.edges.get(link);
        if (held != null && isStillBetween(acting, held, link)) {
            held.destroy();
        }
        data.drop(link);
    }

    /** AE2's own verdict on a grid, or null while it carries itself. */
    @Nullable
    private static String starvationVerdict(@Nullable appeng.api.networking.IGrid grid) {
        if (grid == null) {
            return null;
        }
        if ("CONTROLLER_CONFLICT".equals(controllerStateOf(grid))) {
            return "AE2 reads the controllers on the joined network as CONTROLLER_CONFLICT, which leaves it"
                    + " with no channels at all";
        }
        if (grid.getPathingService() instanceof appeng.me.service.PathingService service
                && service.getAdHocNetworkError() != null
                // The ad-hoc field is only authoritative on a grid AE2 is treating as ad-hoc; a stale error
                // must not drop a merged network that now has a controller.
                && controllerNodes(grid) == 0) {
            return "AE2 set adHocError=" + service.getAdHocNetworkError().name() + " on the joined network";
        }
        return null;
    }

    /**
     * The pre-check. Only two controllerless networks can starve each other - once a controller is in play the
     * ad-hoc budget does not apply - so anything with a controller on either side passes here and is left to
     * {@link #starvationVerdict}. The ceiling used is the <em>smaller</em> of the two: which of the two grid
     * objects survives the merge is AE2's choice, and we do not bet somebody's whole network on it.
     */
    @Nullable
    private static Starvation starvationRisk(IGridNode a, IGridNode b) {
        var gridA = a.getGrid();
        var gridB = b.getGrid();
        // The premise is read off the node list, not off getControllerState(): that answer is a cached field
        // AE2 recomputes on its own schedule, and a wireless merge does not refresh it in the tick it happens.
        if (gridA == null || gridB == null
                || controllerNodes(gridA) > 0 || controllerNodes(gridB) > 0) {
            return null;
        }
        int demand = channelDemand(gridA) + channelDemand(gridB);
        int ceilingA = adHocCeiling(gridA);
        int ceilingB = adHocCeiling(gridB);
        int fits = Math.min(ceilingA, ceilingB);
        if (demand <= fits) {
            return null;
        }
        return new Starvation(demand, fits, ceilingA, ceilingB);
    }

    /**
     * How many AE2 controller nodes a grid holds - the un-lagged version of "does this network have a
     * controller", because {@code getControllerState()} is cached and lags a tick behind a wireless merge.
     */
    private static int controllerNodes(IGrid grid) {
        int controllers = 0;
        for (var node : grid.getNodes()) {
            if (node.getOwner() instanceof appeng.blockentity.networking.ControllerBlockEntity) {
                controllers++;
            }
        }
        return controllers;
    }

    /** The four numbers the merge guard names when it refuses: demand, the binding ceiling, and the two sides. */
    private record Starvation(int demand, int fits, int ceilingA, int ceilingB) {
    }

    /**
     * AE2's own headroom on the square the edge would land on. Refusing here is sound rather than merely
     * cautious: a channel the joined network wants has to pass through this node, so if AE2 has already
     * handed that node everything it can carry, the far side cannot be served either - and the link would
     * only start drawing {@code wireless_ae_per_link_per_tick} for a connection that carries nothing.
     */
    @Nullable
    private static Full fullLanding(IGridNode node) {
        var grid = node == null ? null : node.getGrid();
        int max = node == null ? 0 : node.getMaxChannels();
        // A CANNOT_CARRY node answers 0, and no width is not the same thing as a full one.
        // The controlled-network test is the node count rather than getControllerState() because after a
        // wireless merge the cached state lags a tick - failing open on the one gate whose job is to refuse.
        if (grid == null || max <= 0 || controllerNodes(grid) == 0) {
            return null;
        }
        int used = node.getUsedChannels();
        return used >= max ? new Full(used, max) : null;
    }

    /** The two numbers the landing gate names when it refuses: what the node carries, and what it can carry. */
    private record Full(int used, int max) {
    }

    /**
     * What AE2 would charge for this grid, counted the way it counts: one per node that requires a channel,
     * with a multiblock's members folded into the single slot the multiblock itself takes.
     */
    private static int channelDemand(appeng.api.networking.IGrid grid) {
        var counted = new java.util.HashSet<IGridNode>();
        int need = 0;
        for (IGridNode node : grid.getNodes()) {
            if (!node.hasFlag(appeng.api.networking.GridFlags.REQUIRE_CHANNEL) || !counted.add(node)) {
                continue;
            }
            if (node.hasFlag(appeng.api.networking.GridFlags.MULTIBLOCK)
                    && node.getService(appeng.api.networking.IGridMultiblock.class) != null) {
                // A cast rather than an instanceof pattern: javac reasons the pattern type "subtype of the
                // expression type" through getService's generic and refuses the binding form.
                var multiblock = (appeng.api.networking.IGridMultiblock)
                        node.getService(appeng.api.networking.IGridMultiblock.class);
                for (var members = multiblock.getMultiblockNodes(); members.hasNext(); ) {
                    counted.add(members.next());
                }
            }
            need++;
        }
        return need;
    }

    /** The ad-hoc ceiling of that grid right now - the same number {@code adHocWords} prints. */
    private static int adHocCeiling(appeng.api.networking.IGrid grid) {
        var pathing = grid.getPathingService();
        return pathing == null ? 0 : pathing.getChannelMode().getAdHocNetworkChannels();
    }

    /**
     * The follow-up to a chunk wake: retry only the links that woke, and say so out loud when a wake did not
     * come good. Snapshot the keys before rebuilding - rebuildLink can drop a pair, and walking the live map
     * while it mutates is how a broken endpoint once took down an integrated server.
     */
    private static void tendWakes(ServerLevel acting, Data data) {
        long now = acting.getGameTime();
        for (Link link : List.copyOf(data.urgentUntil.keySet())) {
            Long wake = data.urgentUntil.get(link);
            if (wake == null) {
                continue;
            }
            if (!data.links.contains(link)) {
                data.drop(link);
                continue;
            }
            if (now > wake) {
                data.urgentUntil.remove(link);
                if (!isStillBetween(acting, data.edges.get(link), link)) {
                    Prototype1201.LOGGER.warn("wireless link: {} was not re-established within {} ticks of"
                            + " its chunk waking (self has a node={}, far has a node={}); the {}-tick sweep"
                            + " takes over", describe(link), WAKE_BURST_TICKS, node(acting, link.a()) != null,
                            node(acting, link.b()) != null, SWEEP_TICKS);
                }
                continue;
            }
            if (isStillBetween(acting, data.edges.get(link), link)) {
                data.urgentUntil.remove(link);
                continue;
            }
            if (!rebuildLink(acting, data, link, "wake burst")) {
                data.drop(link);
                data.links.remove(link);
            }
        }
    }

    /** The pass itself, unthrottled: a click, or a test, has to be able to ask for it right now. */
    public static void rebuildNow(ServerLevel acting) {
        Data data = dataIfPresent(acting);
        if (data == null) {
            return;
        }
        for (Iterator<Link> it = data.links.iterator(); it.hasNext(); ) {
            Link link = it.next();
            if (!rebuildLink(acting, data, link, "sweep")) {
                data.drop(link);
                it.remove();
            }
        }
        storeOf(acting).ifPresent(SavedData::setDirty);
    }

    /**
     * A player is taking this block away, so every pairing pointing at this square dies right now, while the
     * machine is still in the world to prove which edge belonged to it. Nothing later can do this job: a
     * player who replaces the machine in the same square answers "device present", so the record would
     * survive and whatever moved in inherits a link belonging to the device that left.
     *
     * @return what was dropped; empty when this square claimed nothing
     */
    public static String noteBlockBroken(LevelAccessor level, BlockPos broken) {
        if (!(level instanceof ServerLevel acting) || acting.isClientSide) {
            return "";
        }
        var where = GlobalPos.of(acting.dimension(), broken);
        boolean claims = false;
        for (ServerLevel each : acting.getServer().getAllLevels()) {
            Data data = dataIfPresent(each);
            if (data != null && data.linksByEndpoint.containsKey(where)) {
                claims = true;
                break;
            }
        }
        if (!claims) {
            return "";
        }
        String report = unlink(acting, where);
        Prototype1201.LOGGER.info("wireless link: broken at {} cleared {}", broken.toShortString(), report);
        return report;
    }

    /**
     * A chunk just woke up, which is the one moment a link is genuinely expected to need rebuilding - so the
     * timed pass can afford to be slow. Only links with an endpoint inside that chunk are touched, and the
     * test is a chunk-coordinate long, not a world query.
     */
    public static void rebuildAround(ServerLevel acting, int chunkX, int chunkZ) {
        Data data = dataIfPresent(acting);
        if (data == null || data.links.isEmpty()) {
            return;
        }
        long woke = net.minecraft.world.level.ChunkPos.asLong(chunkX, chunkZ);
        for (Link link : data.links) {
            if (!inChunk(acting, link.a(), chunkX, chunkZ, woke)
                    && !inChunk(acting, link.b(), chunkX, chunkZ, woke)) {
                continue;
            }
            data.urgentUntil.put(link, acting.getGameTime() + WAKE_BURST_TICKS);
        }
    }

    /**
     * Entry point for {@code ChunkEvent.Load}. That hook can run on a chunk worker; the level data is owned
     * by the server thread, so a worker must never walk it. eco's public {@link ServerTaskUtil} hands the
     * whole wake back to the server thread and swallows the rejection a stopping server can produce.
     */
    public static void wakeChunk(LevelAccessor level, int chunkX, int chunkZ) {
        if (!(level instanceof ServerLevel acting) || acting.isClientSide) {
            return;
        }
        if (acting.getServer().isSameThread()) {
            rebuildAround(acting, chunkX, chunkZ);
            return;
        }
        ServerTaskUtil.executeIfServerRunning(acting,
                () -> rebuildAround(acting, chunkX, chunkZ));
    }

    private static boolean inChunk(ServerLevel acting, GlobalPos at, int chunkX, int chunkZ, long woke) {
        return at.dimension().equals(acting.dimension())
                && net.minecraft.world.level.ChunkPos.asLong(at.pos().getX() >> 4, at.pos().getZ() >> 4) == woke;
    }

    /**
     * One recorded pair, one decision.
     *
     * @param trigger which pass is asking, so the line that reports a dropped record names who killed it
     * @return false when the record is dead and the caller should drop it (an endpoint is no longer a
     *         network device)
     */
    private static boolean rebuildLink(ServerLevel acting, Data data, Link link, String trigger) {
        EndpointSnapshot a = endpointSnapshot(acting, link.a());
        EndpointSnapshot b = endpointSnapshot(acting, link.b());
        if (a.presence() == Presence.GONE || b.presence() == Presence.GONE) {
            GlobalPos gone = a.presence() == Presence.GONE ? link.a() : link.b();
            GlobalPos other = a.presence() == Presence.GONE ? link.b() : link.a();
            Presence otherPresence = a.presence() == Presence.GONE ? b.presence() : a.presence();
            // This is the one decision that deletes a player's pairing, so it names what it saw. The
            // boundary is narrower than "the machine is not ready": presence() asks for a block entity of
            // AE2's hierarchy, not for a node, so a device that was placed one tick ago and has not built
            // its node yet is AWAKE here and survives.
            IGridConnection held = data.edges.get(link);
            data.drop(link);
            Prototype1201.LOGGER.warn("wireless link: dropped {} in {} because {} is no longer a device;"
                            + " there is {} (held edge={}, other end {} is {}, node={})",
                    describe(link), trigger, describe(gone), whatStandsThere(acting, gone),
                    held == null ? "none" : "virtual edge", describe(other), name(otherPresence),
                    (a.presence() == Presence.GONE ? b.node() : a.node()) != null);
            return false;
        }
        // Keep what we can still prove. Rebuilding an edge that is already in the graph buys a full
        // network recalculation and changes nothing, and an endpoint whose chunk is asleep answers
        // null here - which is also how we avoid asking for an edge while one end is missing.
        if (isStillBetween(data.edges.get(link), link, a.node(), b.node())) {
            return true;
        }
        data.edges.remove(link);
        EdgeResult result = ensureEdge(acting, data, link, a.node(), b.node());
        if (result.edge() != null) {
            Prototype1201.LOGGER.info("wireless link: rebuilt {} in {} | {}", describe(link), trigger,
                    readings(result.edge(), result.a(), result.b()));
        }
        return true;
    }

    /** What stands on a recorded position, for the drop line. Only legal from the tick pass on the main thread. */
    private static String whatStandsThere(ServerLevel acting, GlobalPos at) {
        if (!at.dimension().equals(acting.dimension()) || !chunkIsHere(acting, at)) {
            return "unreadable (that dimension is not the one this pass is running in)";
        }
        var block = acting.getBlockState(at.pos()).getBlock();
        var entity = acting.getBlockEntity(at.pos());
        return (block == net.minecraft.world.level.block.Blocks.AIR ? "air" : block.getDescriptionId())
                + ", blockEntity=" + (entity == null ? "none" : entity.getClass().getName());
    }

    private static String name(Presence presence) {
        return switch (presence) {
            case AWAKE -> "awake";
            case ASLEEP -> "asleep";
            case GONE -> "gone";
        };
    }

    /** The endpoint has a block and no node yet: AE2 builds nodes on the block's first tick. */
    private static Reply noNodeYet(ServerLevel acting, GlobalPos at) {
        return Reply.diagnostic(labelText(acting, at)
                + " has no network node yet - bind again in a moment", false);
    }

    /** Brings one recorded pair to "there is an edge between these two nodes", by the cheapest route. */
    private static EdgeResult ensureEdge(ServerLevel acting, Data data, Link link,
                                         @Nullable IGridNode a, @Nullable IGridNode b) {
        if (a == null || b == null) {
            return new EdgeResult(null, null, null, a == null ? link.a() : link.b());
        }
        IGridConnection existing = connectionBetween(a, b);
        if (existing != null) {
            // appeng.me.GridConnection#create throws IllegalStateException for a pair that is already
            // connected, so adopting is the only way this pass can be called twice on the same link.
            data.edges.put(link, existing);
            data.rebuildFailures.remove(link);
            data.givenUp.remove(link);
            return new EdgeResult(existing, existing.a(), existing.b(), null);
        }
        if (data.givenUp.contains(link)) {
            return new EdgeResult(null, null, null, null);
        }
        Long last = data.lastAttemptTick.get(link);
        if (last != null && acting.getGameTime() - last < REBUILD_COOLDOWN_TICKS) {
            return new EdgeResult(null, null, null, null);
        }
        data.lastAttemptTick.put(link, acting.getGameTime());
        IGridConnection created;
        try {
            created = GridHelper.createConnection(a, b);
        } catch (RuntimeException e) {
            // Reached when another pass (or another endpoint's sweep) connected this pair between the scan
            // above and this call. An IllegalStateException here means the edge exists, not that AE2 refused.
            IGridConnection adopted = connectionBetween(a, b);
            if (adopted != null) {
                data.edges.put(link, adopted);
                data.rebuildFailures.remove(link);
                data.givenUp.remove(link);
                return new EdgeResult(adopted, adopted.a(), adopted.b(), null);
            }
            int failures = data.rebuildFailures.merge(link, 1, Integer::sum);
            if (failures >= MAX_REBUILD_ATTEMPTS) {
                data.givenUp.add(link);
                Prototype1201.LOGGER.warn("wireless link: {} was refused {} times, leaving it alone until "
                        + "it is unbound and bound again", describe(link), failures);
            } else {
                Prototype1201.LOGGER.warn("wireless link: createConnection refused {} -> {} (attempt {}): {}",
                        describe(link.a()), describe(link.b()), failures, e.toString());
            }
            return new EdgeResult(null, null, null, null);
        }
        data.edges.put(link, created);
        data.rebuildFailures.remove(link);
        return new EdgeResult(created, a, b, null);
    }

    /**
     * The wireless edge between these two nodes, or null. Deliberately blind to in-world connections:
     * a cable the player built between the same two blocks is not ours to adopt, and taking it would let an
     * unlink destroy a physical connection.
     */
    @Nullable
    private static IGridConnection connectionBetween(IGridNode a, IGridNode b) {
        for (IGridConnection connection : a.getConnections()) {
            if (spans(connection, a, b) && !connection.isInWorld()) {
                return connection;
            }
        }
        return null;
    }

    /** Whether this connection joins exactly these two nodes, either order. */
    private static boolean spans(IGridConnection connection, IGridNode a, IGridNode b) {
        return (connection.a() == a && connection.b() == b) || (connection.a() == b && connection.b() == a);
    }

    /**
     * True only when the reference really is the edge this pair asked for. A node that left the world
     * answers null here, which is what turns "the far chunk went to sleep" and "AE2 dropped our edge" into
     * the same safe answer: stop believing the reference, and let {@link #ensureEdge} sort it out.
     */
    private static boolean isStillBetween(ServerLevel acting, @Nullable IGridConnection held, Link link) {
        return isStillBetween(held, link, node(acting, link.a()), node(acting, link.b()));
    }

    private static boolean isStillBetween(@Nullable IGridConnection held, Link link,
                                          @Nullable IGridNode mainA, @Nullable IGridNode mainB) {
        if (held == null || held.isInWorld()) {
            return false;
        }
        if (spans(held, mainA, mainB)) {
            return true;
        }
        // A plain device that lost and regained its node object (chunk reload) keeps the record; the edge
        // reference no longer spans the new node objects, so it is not ours to trust any more.
        return false;
    }

    /** A connection the player built out of blocks between exactly these two devices. */
    private static boolean physicallyWiredTogether(IGridNode a, IGridNode b) {
        for (IGridConnection connection : a.getConnections()) {
            if (spans(connection, a, b) && connection.isInWorld()) {
                return true;
            }
        }
        return false;
    }

    /** What {@link #ensureEdge} reached: an edge (with its two nodes for the report), or why there is none. */
    private record EdgeResult(@Nullable IGridConnection edge, @Nullable IGridNode a, @Nullable IGridNode b,
                              @Nullable GlobalPos missingNode) {
    }

    // ==================== reading the other mods' blocks without touching their code ====================

    private static boolean presenceIsAwake(ServerLevel acting, GlobalPos at) {
        return presence(acting, at) == Presence.AWAKE;
    }

    private static EndpointSnapshot endpointSnapshot(ServerLevel acting, GlobalPos at) {
        ServerLevel level = levelOf(acting, at.dimension());
        if (level == null || !chunkIsHere(level, at)) {
            return new EndpointSnapshot(Presence.ASLEEP, null);
        }
        var entity = level.getBlockEntity(at.pos());
        if (entity instanceof appeng.me.helpers.IGridConnectedBlockEntity connected) {
            return new EndpointSnapshot(Presence.AWAKE, connected.getGridNode());
        }
        var host = GridHelper.getNodeHost(level, at.pos());
        return new EndpointSnapshot(host == null ? Presence.GONE : Presence.AWAKE, nodeOfHost(host));
    }

    private static Presence presence(ServerLevel acting, GlobalPos at) {
        ServerLevel level = levelOf(acting, at.dimension());
        if (level == null) {
            return Presence.ASLEEP;
        }
        if (!chunkIsHere(level, at)) {
            return Presence.ASLEEP;
        }
        boolean device = level.getBlockEntity(at.pos()) instanceof appeng.me.helpers.IGridConnectedBlockEntity
                || GridHelper.getNodeHost(level, at.pos()) != null;
        return device ? Presence.AWAKE : Presence.GONE;
    }

    /**
     * Null on an asleep endpoint. The node comes from {@code IGridConnectedBlockEntity#getGridNode()}, not
     * from {@code IInWorldGridNodeHost#getGridNode(side)}: the side-based answer only returns a node when
     * that side is exposed, which a machine standing there with no cable on it is not - so asking by side
     * answers null for exactly the devices this feature exists to bind. The side lookup is kept only for
     * hosts that are not block entities of AE2's own hierarchy, i.e. cable-mounted parts.
     */
    private static String blockId(ServerLevel acting, GlobalPos at) {
        ServerLevel level = levelOf(acting, at.dimension());
        if (level == null || !chunkIsHere(level, at)) {
            return "unknown";
        }
        return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(level.getBlockState(at.pos()).getBlock()));
    }

    private static IGridNode node(ServerLevel acting, GlobalPos at) {
        ServerLevel level = levelOf(acting, at.dimension());
        if (level == null || !chunkIsHere(level, at)) {
            return null;
        }
        if (level.getBlockEntity(at.pos()) instanceof appeng.me.helpers.IGridConnectedBlockEntity connected) {
            return connected.getGridNode();
        }
        var host = GridHelper.getNodeHost(level, at.pos());
        if (host == null) {
            return null;
        }
        return nodeOfHost(host);
    }

    @Nullable
    private static IGridNode nodeOfHost(@Nullable IInWorldGridNodeHost host) {
        if (host == null) {
            return null;
        }
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            var node = host.getGridNode(side);
            if (node != null) {
                return node;
            }
            // CableBusContainer.getGridNode(side) prefers a part's external-facing node, then its centre
            // cable. A part-only bus has no centre cable, and ordinary parts deliberately return null for
            // getExternalFacingNode even though their own grid node is valid - ask the hosted part directly.
            if (host instanceof appeng.api.parts.IPartHost partHost) {
                var part = partHost.getPart(side);
                if (part != null) {
                    var partNode = part.getGridNode();
                    if (partNode != null) {
                        return partNode;
                    }
                }
            }
        }
        return null;
    }

    /**
     * The only safe way to ask what is standing at a recorded position: {@code getChunkNow} answers null when
     * this is not the main thread, and on the main thread it answers null unless that chunk is already FULL in
     * memory. Either way a non-null answer means the block-entity read that follows is a cache hit.
     */
    private static boolean chunkIsHere(ServerLevel acting, GlobalPos at) {
        return acting.getChunkSource().getChunkNow(at.pos().getX() >> 4, at.pos().getZ() >> 4) != null;
    }

    /** Whether this thread may read the level at all; {@link #chunkIsHere} already carries this inside it. */
    public static boolean mayReadBlocks(ServerLevel acting) {
        MinecraftServer server = acting.getServer();
        return server != null && server.isSameThread();
    }

    /** Asking for a dimension never loads it: an unloaded one is simply not in the map. */
    private static ServerLevel levelOf(ServerLevel acting, ResourceKey<Level> dimension) {
        if (acting.dimension().equals(dimension)) {
            return acting;
        }
        MinecraftServer server = acting.getServer();
        return server == null ? null : server.getLevel(dimension);
    }

    // ==================== the numbers ====================

    public static String describe(GlobalPos at) {
        return at.dimension().location() + "@" + at.pos().toShortString();
    }

    public static String describe(Link link) {
        return describe(link.a()) + " <-> " + describe(link.b());
    }

    public static Component label(Level looking, GlobalPos at) {
        if (!looking.dimension().equals(at.dimension()) || !looking.isLoaded(at.pos())) {
            return Component.literal(describe(at));
        }
        var state = looking.getBlockState(at.pos());
        if (state.isAir()) {
            return Component.literal(describe(at));
        }
        return state.getBlock().getName().copy()
                .append(Component.literal(coordinateSuffix(looking, at)));
    }

    public static String labelText(ServerLevel acting, GlobalPos at) {
        var owner = levelOf(acting, at.dimension());
        return label(owner == null ? acting : owner, at).getString();
    }

    public static Component labelAnywhere(ServerLevel acting, GlobalPos at) {
        ServerLevel owner = levelOf(acting, at.dimension());
        return label(owner == null ? acting : owner, at);
    }

    public static Component nameAndCoordinates(ServerLevel acting, GlobalPos at) {
        ServerLevel owner = levelOf(acting, at.dimension());
        Level looking = owner == null ? acting : owner;
        if (!looking.isLoaded(at.pos()) || looking.getBlockState(at.pos()).isAir()) {
            return Component.literal(coordinates(at));
        }
        return looking.getBlockState(at.pos()).getBlock().getName().copy()
                .append(Component.literal("@" + coordinates(at)));
    }

    public static String coordinates(GlobalPos at) {
        var position = at.pos();
        return position.getX() + "," + position.getY() + "," + position.getZ();
    }

    /** The pair as the log reads it: both ends named with {@link #labelText}, joined by the same arrow. */
    public static String describeLabelled(ServerLevel acting, Link link) {
        return labelText(acting, link.a()) + " <-> " + labelText(acting, link.b());
    }

    private static String coordinateSuffix(Level looking, GlobalPos at) {
        return looking.dimension().equals(at.dimension())
                ? "@" + at.pos().toShortString()
                : "@" + at.dimension().location() + "@" + at.pos().toShortString();
    }

    private static String readings(IGridConnection edge, IGridNode a, IGridNode b) {
        StringBuilder line = new StringBuilder();
        line.append("edge=").append(edge.isInWorld() ? "in-world" : "virtual");
        if (edge instanceof appeng.me.GridConnection internal) {
            line.append(" max=").append(internal.getMaxChannels())
                    .append(" used=").append(internal.getUsedChannels());
        }
        line.append(" a(max=").append(a == null ? "?" : a.getMaxChannels())
                .append(",used=").append(a == null ? "?" : a.getUsedChannels()).append(')')
                .append(" b(max=").append(b == null ? "?" : b.getMaxChannels())
                .append(",used=").append(b == null ? "?" : b.getUsedChannels()).append(')');
        if (a != null && b != null && a.getGrid() != null) {
            line.append(" sameGrid=").append(a.getGrid() == b.getGrid());
            var grid = a.getGrid();
            var pathing = grid.getPathingService();
            if (pathing != null) {
                line.append(" gridNodes=").append(gridNodes(grid))
                        .append(" mode=").append(pathing.getChannelMode())
                        .append(" controller=").append(pathing.getControllerState())
                        .append(" gridUsed=").append(pathing.getUsedChannels())
                        .append(powerWords(grid))
                        .append(adHocWords(grid));
            }
        }
        return line.toString();
    }
}
