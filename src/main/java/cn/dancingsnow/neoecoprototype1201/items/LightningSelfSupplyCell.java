package cn.dancingsnow.neoecoprototype1201.items;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.grid.crafting.amount.ExactAmount;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOInfiniteResourceCell;
import cn.dancingsnow.neoecoprototype1201.integration.lightning.LightningKeys;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.math.BigInteger;

/**
 * A supply matrix with a finite, persistent budget instead of eco's unbounded infinite resource cell.
 * Ported from the 1.21.1 line, where the budget rode a data component; 1.20.1 has no components, so the
 * same two longs ride the cell stack's NBT under {@code neoecoprototype1201:lightning_budget}.
 */
public final class LightningSelfSupplyCell extends ECOInfiniteResourceCell
        implements LightningSelfSupplyCells.Refillable {

    public record Budget(long high, long extreme) {
        public static final Budget EMPTY = new Budget(0L, 0L);

        public static Budget load(CompoundTag tag) {
            return new Budget(tag.getLong("high"), tag.getLong("extreme"));
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("high", high);
            tag.putLong("extreme", extreme);
            return tag;
        }

        public long forKey(AEKey key) {
            return LightningKeys.highVoltage().equals(key) ? high : extreme;
        }

        public Budget spend(AEKey key, long amount) {
            return LightningKeys.highVoltage().equals(key)
                    ? new Budget(Math.max(0L, high - amount), extreme)
                    : new Budget(high, Math.max(0L, extreme - amount));
        }

        public Budget refilled(long highAmount, long extremeAmount) {
            return new Budget(saturatingAdd(high, highAmount), saturatingAdd(extreme, extremeAmount));
        }

        private static long saturatingAdd(long left, long right) {
            long sum = left + right;
            return sum < 0L ? Long.MAX_VALUE : sum;
        }
    }

    private static final String BUDGET_KEY = "neoecoprototype1201:lightning_budget";

    private final ISaveProvider container;

    public LightningSelfSupplyCell(ItemStack cellStack, ISaveProvider container) {
        super(cellStack, container);
        this.container = container;
        LightningSelfSupplyCells.register(this);
    }

    private LightningSelfSupplyCellItem item() {
        return (LightningSelfSupplyCellItem) cellStack.getItem();
    }

    private void notifySaved() {
        // Tooltip-driven cell inventories have no save provider; their stack still carries the tag.
        if (container != null) {
            container.saveChanges();
        }
    }

    private boolean servable(AEKey what) {
        return what != null && item().suppliesKey(what);
    }

    private Budget budget() {
        CompoundTag outer = cellStack.getTag();
        CompoundTag payload = outer == null ? null : outer.getCompound(BUDGET_KEY);
        return payload == null || payload.isEmpty() ? Budget.EMPTY : Budget.load(payload);
    }

    private void writeBudget(Budget budget) {
        cellStack.getOrCreateTag().put(BUDGET_KEY, budget.save());
    }

    @Override
    public void refill(long highAmount, long extremeAmount) {
        writeBudget(budget().refilled(highAmount, extremeAmount));
        notifySaved();
        markContentChanged();
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource src) {
        return 0L;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource src) {
        if (amount <= 0L || !servable(what)) {
            return 0L;
        }
        Budget current = budget();
        long taken = Math.min(current.forKey(what), amount);
        if (taken <= 0L || mode == Actionable.SIMULATE) {
            return taken;
        }
        writeBudget(current.spend(what, taken));
        notifySaved();
        markContentChanged();
        return taken;
    }

    @Override
    public CellState getStatus() {
        // FULL means "stuffed and cannot take more" and AE2 paints it red. A supply cell never fills up —
        // it just has a budget that refills — so mirror the finite singularity cells: blue while there is
        // something to hand out, green when both tiers are spent.
        Budget current = budget();
        return current.high() > 0L || current.extreme() > 0L ? CellState.NOT_EMPTY : CellState.EMPTY;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        Budget current = budget();
        for (AEKey key : item().suppliedKeys()) {
            out.set(key, current.forKey(key));
        }
    }

    @Override
    public void neoecoae$visitExactAmounts(java.util.function.BiConsumer<AEKey, ExactAmount> visitor) {
        Budget current = budget();
        for (AEKey key : item().suppliedKeys()) {
            visitor.accept(key, ExactAmount.finite(BigInteger.valueOf(current.forKey(key))));
        }
    }

    @Override
    public boolean neoecoae$hasSaturatingListing() {
        return false;
    }
}
