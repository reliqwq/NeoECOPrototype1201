package cn.dancingsnow.neoecoprototype1201.items;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import cn.dancingsnow.neoecoae.api.storage.ECOCellType;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.api.storage.IECOCellHandler;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageCell;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.api.SimplifyTier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 全物品创造元件的接入：与 {@link InfiniteConcreteCellHandler} 同一套"无限仓库"行为，清单是
 * 本模组与 eco 两个命名空间下的全部物品与流体。格子无状态、无需持久化，也不收存入——否则它一挂上去，
 * 网络上任何东西都会被它"吸收"，别的存储矩阵永远存不进。
 *
 * <p>只列这两个命名空间的条目：物品与流体按注册 id 过滤，流体的 source/flowing 两个注册项归一到
 * source 再建 AE2 key，避免同一种流体被列两次。1.21.1 还列它自己的音乐 key（data_energistics），
 * 这条线没有那套机制，故不列。</p>
 *
 * <p>只在第一次被查询时扫注册表（条目在那之前已经注册完），之后复用同一份不可变清单。
 * 1.21.1 的 {@code ExactAmountSource}/{@code neoecoae$visitExactAmounts}/
 * {@code neoecoae$hasSaturatingListing} 三个口子在这个 eco 上不存在，所以这里的
 * "无限"只到列出的量为止：eco 按普通大数取货并按量计费。</p>
 */
public final class AllItemsCreativeCellHandler implements IECOCellHandler {

    private static final Set<String> NAMESPACES =
            Set.of(Prototype1201.MOD_ID, "neoecoae");

    private static final AllItemsCreativeCellHandler INSTANCE = new AllItemsCreativeCellHandler();

    @Nullable
    private static volatile List<AEKey> cachedKeys;

    public static void register() {
        ECOStorageCells.register(INSTANCE);
    }

    /**
     * Every item and fluid our two mods put in a registry, in registry order. A LinkedHashSet keeps
     * that order while dropping the duplicate AE2 would otherwise produce for a fluid's source/flowing
     * pair - those are two registry entries of one fluid but AE2 keys carry the exact Fluid object.
     */
    static List<AEKey> keys() {
        List<AEKey> keys = cachedKeys;
        if (keys != null) {
            return keys;
        }
        Set<AEKey> built = new LinkedHashSet<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!NAMESPACES.contains(id.getNamespace())) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                continue;
            }
            AEItemKey key = AEItemKey.of(item);
            if (key != null) {
                built.add(key);
            }
        }
        for (ResourceLocation id : BuiltInRegistries.FLUID.keySet()) {
            if (!NAMESPACES.contains(id.getNamespace())) {
                continue;
            }
            Fluid fluid = canonicalFluid(BuiltInRegistries.FLUID.get(id));
            if (fluid == null || fluid == Fluids.EMPTY) {
                continue;
            }
            AEFluidKey key = AEFluidKey.of(new FluidStack(fluid, 1));
            if (key != null) {
                built.add(key);
            }
        }
        keys = List.copyOf(built);
        cachedKeys = keys;
        return keys;
    }

    /** Source and Flowing are two registry entries of one fluid; only the source becomes an AE2 key. */
    private static Fluid canonicalFluid(Fluid fluid) {
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
    }

    @Override
    public boolean isCell(ItemStack stack) {
        return stack.getItem() instanceof AllItemsCreativeCellItem;
    }

    @Override
    @Nullable
    public IECOStorageCell getCellInventory(ItemStack stack, @Nullable ISaveProvider saveProvider) {
        return isCell(stack) ? new Cell() : null;
    }

    /** Any AE key whose id belongs to our two mods: items and fluids both qualify. */
    private static boolean isListed(AEKey what) {
        return what != null && NAMESPACES.contains(what.getId().getNamespace());
    }

    /** A stateless endless source listing both mods' items. */
    private static final class Cell implements IECOStorageCell {
        private static final Component DESCRIPTION = Component.translatable(
                "item.neoecoprototype1201.all_items_creative_cell");

        @Override
        public CellState getStatus() {
            return CellState.NOT_EMPTY;
        }

        @Override
        public double getIdleDrain() {
            return AllItemsCreativeCellItem.IDLE_DRAIN;
        }

        @Override
        public boolean canFitInsideCell() {
            // An endless source must not disappear into another storage cell.
            return false;
        }

        @Override
        public void persist() {
            // stateless
        }

        @Override
        public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
            // Deliberately false: absorbing every listed item would starve every other cell on the network.
            return false;
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            // A source, never a sink: deposits are left for real storage.
            return 0;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            return isListed(what) ? amount : 0;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            for (AEKey key : keys()) {
                out.add(key, AllItemsCreativeCellItem.REPORTED_AMOUNT_PER_TYPE);
            }
        }

        @Override
        public Component getDescription() {
            return DESCRIPTION;
        }

        @Override
        public cn.dancingsnow.neoecoae.api.IECOTier getTier() {
            return SimplifyTier.L1;
        }

        @Override
        public ECOCellType getCellType() {
            return AllItemsCreativeCellItem.CELL_TYPE;
        }

        @Override
        public long getStoredItemTypes() {
            return keys().size();
        }

        @Override
        public long getTotalItemTypes() {
            return keys().size();
        }

        @Override
        public long getUsedBytes() {
            return 0;
        }

        @Override
        public long getTotalBytes() {
            return AllItemsCreativeCellItem.REPORTED_BYTES;
        }

        @Override
        public boolean hasInfiniteTypeCapacity() {
            return true;
        }

        @Override
        public boolean isInfiniteStorageEligible() {
            return false;
        }
    }
}
