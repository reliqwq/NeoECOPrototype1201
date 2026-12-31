package cn.dancingsnow.neoecoprototype1201.mixin;

import appeng.api.upgrades.IUpgradeInventory;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.storage.IBasicECOCellItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Version lock: Forge 47.4.20, eco 20.5.11. In that jar {@code ECOStorageCell}'s
 * {@code getCellType()}, {@code getUpgradesInventory()} and {@code getConfigInventory()} each cast
 * {@code cellStack.getItem()} to the concrete {@code ECOStorageCellItem} class, even though the
 * constructor only demands {@code IBasicECOCellItem}. Our pigmee portable matrix enters that engine
 * through {@code PigmeePortableCellEcoInterfaceMixin} (which puts {@code IBasicECOCellItem} on AE2's
 * {@code PortableCellItem}) but not the concrete class, so all three casts would throw
 * {@code ClassCastException} the moment a drive mounted the matrix. Ported from the 1.21.1 line -
 * the three accessor names and the {@code cellStack} field are identical here.
 */
@Mixin(cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell.class)
public abstract class PigmeeStorageCellEcoBridgeMixin {

    @Shadow(remap = false)
    @Final
    protected ItemStack cellStack;

    @Inject(method = "getCellType", at = @At("HEAD"), cancellable = true, remap = false)
    private void neoecoprototype1201$cellTypeViaInterface(CallbackInfoReturnable<cn.dancingsnow.neoecoae.api.storage.ECOCellType> cir) {
        if (this.cellStack.getItem() instanceof IBasicECOCellItem item) {
            cir.setReturnValue(item.getCellType());
        }
    }

    @Inject(method = "getUpgradesInventory", at = @At("HEAD"), cancellable = true, remap = false)
    private void neoecoprototype1201$upgradesViaInterface(CallbackInfoReturnable<IUpgradeInventory> cir) {
        if (this.cellStack.getItem() instanceof IBasicECOCellItem item) {
            cir.setReturnValue(item.getUpgrades(this.cellStack));
        }
    }

    @Inject(method = "getConfigInventory", at = @At("HEAD"), cancellable = true, remap = false)
    private void neoecoprototype1201$configViaInterface(CallbackInfoReturnable<ConfigInventory> cir) {
        if (this.cellStack.getItem() instanceof IBasicECOCellItem item) {
            cir.setReturnValue(item.getConfigInventory(this.cellStack));
        }
    }
}
