package cn.dancingsnow.neoecoprototype1201.mixin;

import cn.dancingsnow.neoecoprototype1201.blockentity.crafting.SimplifyPatternProviderBlockEntity;
import cn.dancingsnow.neoecoprototype1201.part.SimplifyPatternProviderPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Let AdvancedAE's pattern-provider upgrade accept our L1 block and cable part.
 *
 * <p>AAE checks the vanilla AE2 class directly, then falls back to {@code Addons.EXPATTERNPROVIDER}
 * plus {@code ExtendedAEPlugin}. We have to pass both branches: the addon gate is opened here, and
 * the two provider predicates below are the real filter. Keeping the target classes as strings and
 * using {@code @Pseudo} means this class never resolves an optional mod at load time.
 */
@Pseudo
@Mixin(targets = "net.pedroksl.advanced_ae.common.items.AdvPatternProviderUpgradeItem", remap = false)
public abstract class AdvancedAEPatternUpgradeMixin {
    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/Addons;isLoaded()Z"))
    private boolean neoecoprototype$keepExtendedAeGateForL1(@Coerce Object addon) {
        // The provider redirects below reject every class we do not own, so this gate can stay open
        // even when ExtendedAE is absent. 1.21.1 used @Local to check the target here; this line has
        // no MixinExtras dependency and the result is the same.
        return true;
    }

    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/eae/ExtendedAEPlugin;isEntityProvider(Ljava/lang/Class;)Z"))
    private boolean neoecoprototype$includeL1BlockProvider(Class<?> type) {
        return type == SimplifyPatternProviderBlockEntity.class
                || type.getName().equals("com.glodblock.github.extendedae.common.tileentities.TileExPatternProvider");
    }

    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/eae/ExtendedAEPlugin;isPartProvider(Ljava/lang/Class;)Z"))
    private boolean neoecoprototype$includeL1PartProvider(Class<?> type) {
        return type == SimplifyPatternProviderPart.class
                || type.getName().equals("com.glodblock.github.extendedae.common.parts.PartExPatternProvider");
    }
}
