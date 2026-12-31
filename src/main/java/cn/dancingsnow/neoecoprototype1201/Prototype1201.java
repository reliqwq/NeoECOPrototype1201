package cn.dancingsnow.neoecoprototype1201;

import cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity;
import cn.dancingsnow.neoecoprototype1201.block.computation.SimplifyComputationSystemBlock;
import cn.dancingsnow.neoecoprototype1201.multiblock.calculator.SimplifyComputationClusterCalculator;
import cn.dancingsnow.neoecoprototype1201.multiblock.calculator.SimplifyCraftingClusterCalculator;
import cn.dancingsnow.neoecoprototype1201.multiblock.calculator.SimplifyStorageClusterCalculator;
import cn.dancingsnow.neoecoprototype1201.registration.ModBlockEntities;
import cn.dancingsnow.neoecoprototype1201.registration.ModRegistration;
import cn.dancingsnow.neoecoprototype1201.registration.PipeCapabilityBridge;
import cn.dancingsnow.neoecoprototype1201.integration.appmek.AppMekIntegration;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** 1.20.1 line of the L1 storage addon. See the README for the scope of this checkout. */
@Mod(Prototype1201.MOD_ID)
public final class Prototype1201 {
    public static final String MOD_ID = "neoecoprototype1201";
    public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(Prototype1201.class);

    /** Forge 47 only ever calls a no-argument constructor; the injected bus is NeoForge-only. */
    public Prototype1201() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        cn.dancingsnow.neoecoprototype1201.registration.ColdContent.register(modBus);
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(
                net.minecraftforge.fml.config.ModConfig.Type.SERVER,
                cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig.SPEC);
        ModRegistration.BLOCKS.register(modBus);
        ModRegistration.BLOCK_ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        Registration.ITEMS.register(modBus);
        // The chemical family exists only with Applied Mekanistics loaded, and the check has to live in
        // this method: taking the branch is what keeps the jar from ever resolving the third party on a
        // machine that does not have it. Entries must be added before the registry event fires, so this is
        // the constructor rather than commonSetup.
        if (ModList.get().isLoaded("appmek")) {
            AppMekIntegration.register(Registration.ITEMS);
        }
        // The growing cells' engine registers before anything can ask for a cell: the bank is derived
        // from the world clock, so there is no setup ordering to respect beyond this list existing.
        cn.dancingsnow.neoecoprototype1201.items.SingularityCellHandler.register();
        // Same shape as the chemical family above, and the same reason for the branch living here: taking
        // it is what keeps this jar from resolving appflux on a machine that does not have it, because
        // eco's FE cell constructor hands FluxKeyType.TYPE to its own superclass. That is safe only because
        // the reference sits in a method body - the omni family could not be shipped this way, since its
        // superclass chain itself reaches OmniCells and Forge 1.20.1 force-loads every class in our jar
        // while building event handlers.
        if (ModList.get().isLoaded("appflux")) {
            cn.dancingsnow.neoecoprototype1201.integration.appflux.FeStorageIntegration
                    .register(Registration.ITEMS);
        }
        // The small-bulk (小宗) family as a whole, gated the same way and for a different reason than the
        // two above: nothing in it names MEGA Cells at all - the items are ours, their cell types are looked
        // up by id (neoecoae:mega_item, mega_fluid) and the MEGA items only appear inside recipe JSONs - so
        // the gate is not about must-resolve references. It is about the rows: eco registers those two cell
        // types from its own MEGA Cells integration, which the dev server log confirms runs only when the
        // mod is present ("Loading integration …integration.megacells.MegaCellsIntegration"). Registering
        // the family without it would leave cells whose supplier throws the moment the registry event asks.
        if (ModList.get().isLoaded("megacells")) {
            cn.dancingsnow.neoecoprototype1201.integration.megacells.SmallBulkIntegration
                    .register(Registration.ITEMS);
        }
        Registration.TABS.register(modBus);
        Registration.RECIPE_TYPES.register(modBus);
        Registration.RECIPE_SERIALIZERS.register(modBus);
        Registration.MENUS.register(modBus);
        cn.dancingsnow.neoecoprototype1201.worldgen.ModWorldgen.STRUCTURE_TYPES.register(modBus);
        cn.dancingsnow.neoecoprototype1201.worldgen.ModWorldgen.STRUCTURE_PIECES.register(modBus);
        // AE2's part-model table is write-once and freezes during model resolution, which happens before
        // any client-setup handler runs - so this is the one phase that can still write it. See
        // Prototype1201Client#registerPartModels for the launch crash this prevents.
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            Prototype1201Client.registerPartModels();
        }
        modBus.addListener(Prototype1201::commonSetup);
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::serverStopping);
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::serverTick);
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::levelUnload);
        MinecraftForge.EVENT_BUS.addListener(
                cn.dancingsnow.neoecoprototype1201.event.MeteoriteColdField::onPlayerTick);
        MinecraftForge.EVENT_BUS.addListener(
                cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipeReloadListener::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(
                cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipeReloadListener::onTagsUpdated);
        MinecraftForge.EVENT_BUS.addListener(
                cn.dancingsnow.neoecoprototype1201.recipe.ProcessorAssemblerRecipeReloadListener::onServerAboutToStart);
        // The wireless link family's four world hooks. All four refuse a client level inside the callee, so
        // these are plain registrations; the config switch is read live where it matters (sweep, auto-connect).
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::onChunkLoad);
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::onBlockBroken);
        MinecraftForge.EVENT_BUS.addListener(Prototype1201::onBlockPlaced);
    }

    /** One pass per level per tick: the slow sweep, the wake burst and the auto-connect retries all ride it. */
    private static void onLevelTick(net.minecraftforge.event.TickEvent.LevelTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || event.level.isClientSide()) {
            return;
        }
        if (!cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig.WIRELESS_LINKS.get()) {
            return;
        }
        cn.dancingsnow.neoecoprototype1201.event.WirelessLinks.processAutoConnect(event.level);
        cn.dancingsnow.neoecoprototype1201.event.WirelessLinks.sweep(event.level);
    }

    /**
     * The event that actually matters is a chunk waking up next to a link. ChunkEvent.Load still fires
     * before AE2 has built the endpoint's node (that happens on the block entity's first tick), so what
     * this really buys is the short burst of follow-up passes it arms - the link comes back in under a
     * second instead of on the next slow sweep.
     */
    private static void onChunkLoad(net.minecraftforge.event.level.ChunkEvent.Load event) {
        net.minecraft.world.level.LevelAccessor loadedLevel = event.getLevel();
        if (loadedLevel == null || loadedLevel.isClientSide()) {
            return;
        }
        if (!cn.dancingsnow.neoecoprototype1201.config.NeoECOPrototypeServerConfig.WIRELESS_LINKS.get()) {
            return;
        }
        cn.dancingsnow.neoecoprototype1201.event.WirelessLinks.wakeChunk(
                loadedLevel, event.getChunk().getPos().x, event.getChunk().getPos().z);
    }

    /**
     * A broken endpoint has to lose its pairing at the moment of the break: a later pass can only ask
     * whether some device stands on that square, and a player who replaces the machine answers yes, so the
     * new device would inherit the link of the one that left. Deliberately not gated on the switch: a
     * pairing recorded while the feature was on must stop claiming a coordinate once the machine is gone.
     */
    private static void onBlockBroken(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        cn.dancingsnow.neoecoprototype1201.event.WirelessLinks.noteBlockBroken(
                event.getLevel(), event.getPos());
    }

    /** Starts an auto-connect attempt after a player places a device while carrying a marked wireless card. */
    private static void onBlockPlaced(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof net.minecraft.server.level.ServerLevel server)
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                || player instanceof net.minecraftforge.common.util.FakePlayer) {
            return;
        }
        cn.dancingsnow.neoecoprototype1201.event.WirelessLinks.queueAutoConnect(player, server, event.getPos());
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        // First, because everything below reads types that must already exist: AE2's representative-item
        // table is filled here rather than at registry time (see ModBlockEntities#registerRepresentativeItems).
        ModBlockEntities.registerRepresentativeItems();
        // The pigmee crossover family's two cell bridges: the AE2 drive handler answers only the pink
        // matrix, the eco-drive handler only the portable one. Both are no-ops on behaviour until a
        // pigmee stack is actually mounted, so registering unconditionally is safe; the creative tab
        // and JEI/EMI entries gate on Registration#pigmeeCompatLoaded instead.
        cn.dancingsnow.neoecoprototype1201.items.PigmeeNativeDriveCellHandler.register();
        cn.dancingsnow.neoecoprototype1201.items.PigmeePortableEcoCellHandler.register();
        // AE2's upgrade table is keyed by machine item. Both assembler families are our own BlockItems,
        // so register the same speed/energy allowances as the 1.21.1 line (L1: 5 speed + 5 energy,
        // EC9: 6 speed + 5 energy); without this the L1 panel rejects speed cards and its interval
        // never shortens. All four share AE2's assembler tooltip group.
        var assemblerGroup = appeng.core.localization.GuiText.MolecularAssembler.getTranslationKey();
        appeng.api.upgrades.Upgrades.add(
                appeng.core.definitions.AEItems.SPEED_CARD.asItem(),
                ModRegistration.SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK.get().asItem(), 5,
                assemblerGroup);
        appeng.api.upgrades.Upgrades.add(
                appeng.core.definitions.AEItems.ENERGY_CARD.asItem(),
                ModRegistration.SIMPLIFY_STONECUTTING_ASSEMBLER_BLOCK.get().asItem(), 5,
                assemblerGroup);
        appeng.api.upgrades.Upgrades.add(
                appeng.core.definitions.AEItems.SPEED_CARD.asItem(),
                ModRegistration.EC9_PROCESSOR_ASSEMBLER_BLOCK.get().asItem(), 6,
                assemblerGroup);
        appeng.api.upgrades.Upgrades.add(
                appeng.core.definitions.AEItems.ENERGY_CARD.asItem(),
                ModRegistration.EC9_PROCESSOR_ASSEMBLER_BLOCK.get().asItem(), 5,
                assemblerGroup);
        // AE2's upgrade table is keyed by the machine *item*, and both of our interfaces are our own
        // BlockItem instances rather than AE2's, so nothing upstream registers an allowance for them and
        // each would open an empty upgrade panel. Two cards, one each, in AE2's own interface group - the
        // group is what keeps the card tooltip's "can be installed in" line collapsed onto AE2's entry
        // instead of growing a second line with our names.
        var interfaceGroup = appeng.core.localization.GuiText.Interface.getTranslationKey();
        for (var item : java.util.List.<net.minecraft.world.level.ItemLike>of(
                ModRegistration.SIMPLIFY_POWERED_ME_INTERFACE_BLOCK.get().asItem(),
                ModRegistration.SUPERCONDUCTIVE_INTERFACE_BLOCK.get().asItem())) {
            appeng.api.upgrades.Upgrades.add(
                    appeng.core.definitions.AEItems.CRAFTING_CARD.asItem(), item, 1, interfaceGroup);
            appeng.api.upgrades.Upgrades.add(
                    appeng.core.definitions.AEItems.FUZZY_CARD.asItem(), item, 1, interfaceGroup);
        }
        // The fourth line of that same panel is appflux's, and it is the one allowance this line was
        // missing; see FeStorageIntegration#registerUpgradeCards for why the read has to sit behind a gate.
        if (ModList.get().isLoaded("appflux")) {
            cn.dancingsnow.neoecoprototype1201.integration.appflux.FeStorageIntegration
                    .registerUpgradeCards();
        }
        // Both hosts are our subclasses, but neither can hand over its calculator any other way: eco's
        // host constructors take (type, pos, state, tier) and install eco's own calculator through that,
        // so the per-type table is the only hand-over point - and it must come after the types exist.
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.COMPUTATION_SYSTEM.get(),
                SimplifyComputationClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.CRAFTING_SYSTEM.get(),
                SimplifyCraftingClusterCalculator::new);
        // Every storage member, not just the host: AE2's flood-fill can start the scan from whichever node
        // changed, and eco's own drive/vent/energy-cell constructors install eco's L4 calculator, so a scan
        // starting there would validate our shell against eco's geometry and never form.
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.STORAGE_HOST.get(),
                SimplifyStorageClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.DRIVE.get(),
                SimplifyStorageClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.STORAGE_VENT.get(),
                SimplifyStorageClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.ENERGY_CELL.get(),
                SimplifyStorageClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.STORAGE_CASING.get(),
                SimplifyStorageClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.STORAGE_INTERFACE.get(),
                SimplifyStorageClusterCalculator::new);
        NEBlockEntity.registerCalculatorFactory(ModBlockEntities.STORAGE_NETWORK_INTERFACE.get(),
                SimplifyStorageClusterCalculator::new);
        // Same shape of gap as the calculator table above: eco's pipe-facing capabilities are keyed by
        // BlockEntityType, so our types have to be handed over one by one.
        PipeCapabilityBridge.register();
        LOGGER.info("bound our hatch, drive, pattern bus and computation drive to eco's pipe capability table");
        // The infinite concrete matrix is vanilla-only, so its handler needs no mod check. eco's own drive
        // asks this table for every stack it mounts, which is what makes a stateless cell like ours work
        // without eco ever knowing the item.
        event.enqueueWork(cn.dancingsnow.neoecoprototype1201.items.InfiniteConcreteCellHandler::register);
        // Creative-only everything-cell: it only reacts to its own item, and its key list is read lazily
        // on first use, so no mod check or extra ordering is involved.
        event.enqueueWork(cn.dancingsnow.neoecoprototype1201.items.AllItemsCreativeCellHandler::register);
        // The script-made endless source: it only reacts to its own item class, and the key resolves
        // lazily, so registering it early costs nothing in packs without KubeJS.
        event.enqueueWork(cn.dancingsnow.neoecoprototype1201.items.CustomInfiniteCellHandler::register);
        // eco 20.5.11's two public workstation doors: our L1 assembler card and its recipe adapter.
        cn.dancingsnow.neoecoprototype1201.registration.ProcessorAssemblyWorkstationSupport.register();
        registerEnergizedMEChestMenu();
        registerDissociatorMenu();
        registerAssemblerMenu();
        registerProviderMenu();
        registerPoweredInterfacePartMenu();
        reportInterfaceMixinApplied();
    }

    /**
     * Teaching AE2 to open our assembler menu. {@code MenuOpener} is AE2's own table of
     * "menu type - how do I ask the server to open it", and AE2 only fills it through
     * {@code MenuTypeBuilder}, which on this line can name an entry only inside AE2's own namespace. Our
     * type therefore joins the table by hand, writing the same two values AE2's builder writes so its
     * client-side reader finds what it expects.
     */
    /** The single-cell menu of the EC1 and energized ME chests, opened through AE2's locator. */
    private static void registerEnergizedMEChestMenu() {
        var menuType = Registration.ENERGIZED_ME_CHEST_MENU.get();
        appeng.menu.MenuOpener.addOpener(menuType, (player, locator, linked) -> {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
                return false;
            }
            var host = locator.locate(player,
                    cn.dancingsnow.neoecoprototype1201.blockentity.storage.EnergizedMEChestBlockEntity.class);
            if (host == null) {
                appeng.core.AELog.warn("Energized ME chest menu opener could not locate host for %s", locator);
                return false;
            }
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer,
                    new net.minecraft.world.SimpleMenuProvider((windowId, inventory, p) -> {
                        var menu = new cn.dancingsnow.neoecoprototype1201.menu.EnergizedMEChestMenu(
                                menuType, windowId, inventory, host);
                        menu.setLocator(locator);
                        menu.setReturnedFromSubScreen(linked);
                        return menu;
                    }, host.getBlockState().getBlock().getName()),
                    buffer -> {
                        appeng.menu.locator.MenuLocators.writeToPacket(buffer, locator);
                        buffer.writeBoolean(linked);
                    });
            return true;
        });
    }

    /** The native 1.20.1 dissociator menu, opened through AE2's locator. */
    private static void registerDissociatorMenu() {
        var menuType = Registration.METEORITE_DISSOCIATOR_MENU.get();
        appeng.menu.MenuOpener.addOpener(menuType, (player, locator, linked) -> {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
                return false;
            }
            var host = locator.locate(player,
                    cn.dancingsnow.neoecoprototype1201.blockentity.dissociation
                            .MeteoriteDissociatorBlockEntity.class);
            if (host == null) {
                return false;
            }
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer,
                    new net.minecraft.world.SimpleMenuProvider((windowId, inventory, p) -> {
                        var menu = new cn.dancingsnow.neoecoprototype1201.menu.MeteoriteDissociatorMenu(
                                menuType, windowId, inventory, host);
                        menu.setLocator(locator);
                        menu.setReturnedFromSubScreen(linked);
                        return menu;
                    }, host.getBlockState().getBlock().getName()),
                    buffer -> appeng.menu.locator.MenuLocators.writeToPacket(buffer, locator));
            return true;
        });
    }

    private static void registerAssemblerMenu() {
        var menuType = Registration.PROCESSOR_ASSEMBLER_MENU.get();
        appeng.menu.MenuOpener.addOpener(menuType, (player, locator, linked) -> {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
                return false;
            }
            var host = locator.locate(player,
                    cn.dancingsnow.neoecoprototype1201.blockentity.crafting
                            .SimplifyStonecuttingAssemblerBlockEntity.class);
            if (host == null) {
                return false;
            }
            // Built from the resolved host, not from the packet: this is how AE2's own MenuTypeBuilder opens
            // a machine menu, and on this line MenuType.create's third argument is the buffer, which only the
            // client ever has.
            var finalHost = host;
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer,
                    new net.minecraft.world.SimpleMenuProvider((windowId, inventory, p) -> {
                        var menu = new cn.dancingsnow.neoecoprototype1201.menu.ProcessorAssemblerMenu(
                                windowId, inventory, finalHost);
                        menu.setLocator(locator);
                        return menu;
                    }, finalHost.getBlockState().getBlock().getName()),
                    buffer -> {
                        appeng.menu.locator.MenuLocators.writeToPacket(buffer, locator);
                        buffer.writeBoolean(linked);
                    });
            return true;
        });
        LOGGER.info("registered the processor assembler menu as {}",
                net.minecraftforge.registries.ForgeRegistries.MENU_TYPES.getKey(menuType));
    }

    /**
     * The same two steps for the provider's menu: Forge owns the type, so {@code MenuOpener} - AE2's own
     * "how do I ask the server to open this" table - has to be told by hand or {@code MenuOpener.open} logs
     * "Trying to open menu for unknown menu type" and nothing happens.
     *
     * <p>The host is looked up by the interface rather than by a class: this generation's
     * {@code PatternProviderLogicHost} is what both the block entity and, if it ever ships, the cable part
     * answer with, so one opener covers both.
     */
    private static void registerProviderMenu() {
        var menuType = Registration.L1_PATTERN_PROVIDER_MENU.get();
        appeng.menu.MenuOpener.addOpener(menuType, (player, locator, linked) -> {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
                return false;
            }
            var host = locator.locate(player,
                    appeng.helpers.patternprovider.PatternProviderLogicHost.class);
            if (host == null) {
                return false;
            }
            var finalHost = host;
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer,
                    new net.minecraft.world.SimpleMenuProvider((windowId, inventory, p) -> {
                        var menu = new cn.dancingsnow.neoecoprototype1201.menu.L1PatternProviderMenu(
                                menuType, windowId, inventory, finalHost);
                        // Not a formality: AE2's priority tab reaches the server as SwitchGuisPacket, whose
                        // handler reads the *server-side* menu's locator and returns without a word when it is
                        // null. Forge hands the locator only to the client's buffer, and AEBaseMenu's constructor
                        // never stores it, so an opener that forgets this line ships a dead button.
                        menu.setLocator(locator);
                        menu.setReturnedFromSubScreen(linked);
                        return menu;
                    }, net.minecraft.network.chat.Component.translatable(
                            "block." + Prototype1201.MOD_ID + ".simplify_pattern_provider")),
                    buffer -> {
                        appeng.menu.locator.MenuLocators.writeToPacket(buffer, locator);
                        buffer.writeBoolean(linked);
                    });
            return true;
        });
        LOGGER.info("registered the L1 pattern provider menu as {}",
                net.minecraftforge.registries.ForgeRegistries.MENU_TYPES.getKey(menuType));
    }

    private static void registerPoweredInterfacePartMenu() {
        var menuType = Registration.POWERED_INTERFACE_PART_MENU.get();
        appeng.menu.MenuOpener.addOpener(menuType, (player, locator, linked) -> {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
                LOGGER.warn("L1 interface menu requested for non-server player {}", player.getGameProfile().getName());
                return false;
            }
            var host = locator.locate(player, appeng.helpers.InterfaceLogicHost.class);
            if (host == null) {
                LOGGER.warn("L1 interface menu locator {} did not resolve an InterfaceLogicHost for {}",
                        locator, player.getGameProfile().getName());
                return false;
            }
            LOGGER.info("Opening 18-slot L1 interface menu for {} from {} ({})",
                    player.getGameProfile().getName(), locator, host.getClass().getName());
            var finalHost = host;
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer,
                    new net.minecraft.world.SimpleMenuProvider((windowId, inventory, p) -> {
                        var menu = new cn.dancingsnow.neoecoprototype1201.menu.PoweredInterfacePartMenu(
                                menuType, windowId, inventory, finalHost);
                        menu.setLocator(locator);
                        menu.setReturnedFromSubScreen(linked);
                        return menu;
                    }, net.minecraft.network.chat.Component.translatable(
                            "item." + Prototype1201.MOD_ID + ".cable_powered_me_interface")),
                    buffer -> {
                        appeng.menu.locator.MenuLocators.writeToPacket(buffer, locator);
                        buffer.writeBoolean(linked);
                    });
            return true;
        });
        LOGGER.info("registered the shared 18-slot interface menu as {}",
                net.minecraftforge.registries.ForgeRegistries.MENU_TYPES.getKey(menuType));
    }

    /**
     * Whether the 8192 accessor really landed on AE2's class. This is the one mixin we ship, and an
     * unregistered config fails without any error of its own: {@code (InterfaceLogicAccess) (Object) logic}
     * just throws a ClassCastException at the moment a player places the block, which reads like a bug in
     * the block. The registration path differs per environment - the release jar declares its config through
     * the {@code MixinConfigs} manifest attribute while a dev run gets it from {@code --mixin.config} - so the
     * only thing both have in common is this reading.
     */
    private static void reportInterfaceMixinApplied() {
        boolean applied = false;
        for (Class<?> provided : appeng.helpers.InterfaceLogic.class.getInterfaces()) {
            if (provided == cn.dancingsnow.neoecoprototype1201.mixin.InterfaceLogicAccess.class) {
                applied = true;
            }
        }
        if (applied) {
            LOGGER.info("L1 interface accessor is mixed into appeng.helpers.InterfaceLogic; "
                    + "a superconductive marker may stock {}",
                    cn.dancingsnow.neoecoprototype1201.integration.ae2.OversizeInterfaceLogic.MAX_AMOUNT);
        } else {
            LOGGER.warn("L1 interface accessor is NOT mixed into appeng.helpers.InterfaceLogic - the "
                    + "mixin config did not register, so the 8192 marker cap is inactive and placing a "
                    + "superconductive interface will throw. Release jar needs MixinConfigs in its manifest; "
                    + "a dev run needs --mixin.config neoecoprototype1201.mixins.json.");
        }
    }

    private static void serverStopping(ServerStoppingEvent event) {
        // The parked shapes are keyed by dimension id, so they outlive a save; drop them with the server.
        SimplifyComputationSystemBlock.clearPendingShapes();
        cn.dancingsnow.neoecoprototype1201.items.MigrationManager.clearSessions();
    }

    private static void serverTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || event.getServer() == null) {
            return;
        }
        for (net.minecraft.server.level.ServerLevel level : event.getServer().getAllLevels()) {
            cn.dancingsnow.neoecoprototype1201.items.MigrationManager.tick(level);
        }
        // The lightning self-supply matrix's refill clock: one shared counter, budgets topped up
        // every 600 ticks regardless of how many dimensions hold live cells.
        cn.dancingsnow.neoecoprototype1201.items.LightningSelfSupplyCells.onServerTick();
    }

    private static void levelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            cn.dancingsnow.neoecoprototype1201.items.MigrationManager.discard(serverLevel);
        }
    }
}
