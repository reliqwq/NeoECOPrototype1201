package cn.dancingsnow.neoecoprototype1201.integration.ae2;

import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.parts.crafting.PatternProviderPart;
import cn.dancingsnow.neoecoprototype1201.blockentity.crafting.SimplifyPatternProviderBlockEntity;
import cn.dancingsnow.neoecoprototype1201.part.SimplifyPatternProviderPart;

/**
 * Make our L1 pattern providers look like AE2's own ones to addon upgrade items.
 *
 * <p>Both ExtendedAE's {@code ItemUpgrade} and AdvancedAE's provider upgrade key their maps by the
 * concrete class. Our provider subclasses AE2's class, so without normalisation the upgrade item
 * sees an unknown class and silently does nothing. EAE registers the vanilla classes as upgrade
 * targets, which is why we map to them rather than adding our own entries to someone else's map.
 */
public final class PatternProviderUpgradeTarget {
    private PatternProviderUpgradeTarget() {
    }

    public static Class<?> normalize(Class<?> type) {
        if (type == SimplifyPatternProviderBlockEntity.class) {
            return PatternProviderBlockEntity.class;
        }
        if (type == SimplifyPatternProviderPart.class) {
            return PatternProviderPart.class;
        }
        return type;
    }
}
