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
 *
 * <p>The use handler is named {@code useOn} in the deobfuscated dev jar and {@code m_6225_} in the
 * published production jar. With {@code remap = false} and no refmap on this line, we register both
 * names with {@code require = 0}; whichever exists in the running jar is the one that applies.
 */
@Pseudo
@Mixin(targets = "net.pedroksl.advanced_ae.common.items.AdvPatternProviderUpgradeItem", remap = false)
public abstract class AdvancedAEPatternUpgradeMixin {
    @Redirect(method = "useOn", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/Addons;isLoaded()Z"))
    private boolean neoecoprototype$keepExtendedAeGateForL1(@Coerce Object addon) {
        return openAddonGateForL1();
    }

    @Redirect(method = "useOn", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/eae/ExtendedAEPlugin;isEntityProvider(Ljava/lang/Class;)Z"))
    private boolean neoecoprototype$includeL1BlockProvider(Class<?> type) {
        return includeBlockProvider(type);
    }

    @Redirect(method = "useOn", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/eae/ExtendedAEPlugin;isPartProvider(Ljava/lang/Class;)Z"))
    private boolean neoecoprototype$includeL1PartProvider(Class<?> type) {
        return includePartProvider(type);
    }

    @Redirect(method = "m_6225_", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/Addons;isLoaded()Z"))
    private boolean neoecoprototype$keepExtendedAeGateForL1Srg(@Coerce Object addon) {
        return openAddonGateForL1();
    }

    @Redirect(method = "m_6225_", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/eae/ExtendedAEPlugin;isEntityProvider(Ljava/lang/Class;)Z"))
    private boolean neoecoprototype$includeL1BlockProviderSrg(Class<?> type) {
        return includeBlockProvider(type);
    }

    @Redirect(method = "m_6225_", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/pedroksl/advanced_ae/xmod/eae/ExtendedAEPlugin;isPartProvider(Ljava/lang/Class;)Z"))
    private boolean neoecoprototype$includeL1PartProviderSrg(Class<?> type) {
        return includePartProvider(type);
    }

    private static boolean openAddonGateForL1() {
        // The provider redirects below reject every class we do not own, so this gate can stay open
        // even when ExtendedAE is absent. 1.21.1 used @Local to check the target here; this line has
        // no MixinExtras dependency and the result is the same.
        return true;
    }

    private static boolean includeBlockProvider(Class<?> type) {
        return type == SimplifyPatternProviderBlockEntity.class
                || type.getName().equals("com.glodblock.github.extendedae.common.tileentities.TileExPatternProvider");
    }

    private static boolean includePartProvider(Class<?> type) {
        return type == SimplifyPatternProviderPart.class
                || type.getName().equals("com.glodblock.github.extendedae.common.parts.PartExPatternProvider");
    }
}
