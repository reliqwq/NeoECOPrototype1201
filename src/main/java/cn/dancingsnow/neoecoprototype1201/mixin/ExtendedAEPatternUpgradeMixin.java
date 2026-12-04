package cn.dancingsnow.neoecoprototype1201.mixin;

import cn.dancingsnow.neoecoprototype1201.integration.ae2.PatternProviderUpgradeTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Let ExtendedAE's upgrade item recognise our L1 pattern providers.
 *
 * <p>EAE keys both {@code BLOCK_MAP} and {@code PART_MAP} by the target's concrete class. In the
 * 1.20.1 build all three lookups in {@code useOn} are {@code Object.getClass()} calls: ordinal 0 is
 * the block entity, 1 and 2 are the part lookups. The 1.21.1 line redirected one {@code Object} and
 * one {@code IPart} call instead - that split does not exist in this jar.
 */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.items.ItemUpgrade", remap = false)
public abstract class ExtendedAEPatternUpgradeMixin {
    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Ljava/lang/Object;getClass()Ljava/lang/Class;", ordinal = 0))
    private Class<?> neoecoprototype$matchAddonBlockUpgradeTarget(Object target) {
        return PatternProviderUpgradeTarget.normalize(target.getClass());
    }

    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Ljava/lang/Object;getClass()Ljava/lang/Class;", ordinal = 1))
    private Class<?> neoecoprototype$matchAddonPartUpgradeTarget(Object target) {
        return PatternProviderUpgradeTarget.normalize(target.getClass());
    }

    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Ljava/lang/Object;getClass()Ljava/lang/Class;", ordinal = 2))
    private Class<?> neoecoprototype$matchAddonPartUpgradeTargetAgain(Object target) {
        return PatternProviderUpgradeTarget.normalize(target.getClass());
    }
}
