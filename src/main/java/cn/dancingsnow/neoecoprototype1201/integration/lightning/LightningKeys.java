package cn.dancingsnow.neoecoprototype1201.integration.lightning;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import net.minecraftforge.fml.ModList;

import java.util.List;

/**
 * The optional AE2LT half of the lightning matrix. Every ae2lt class name lives inside a method body
 * wrapped by {@code ModList.isLoaded("ae2lt")}, per AGENTS §2: on Forge 1.20.1 the event table
 * force-loads every class in the jar, so an unconditional third-party reference anywhere outside this
 * shape would crash the boot on a pack without the addon. Nothing here runs unless the caller already
 * checked the gate.
 */
public final class LightningKeys {
    private LightningKeys() {
    }

    public static List<AEKey> keys() {
        return List.of(highVoltage(), extremeHighVoltage());
    }

    public static AEKey highVoltage() {
        return com.moakiee.ae2lt.me.key.LightningKey.HIGH_VOLTAGE;
    }

    public static AEKey extremeHighVoltage() {
        return com.moakiee.ae2lt.me.key.LightningKey.EXTREME_HIGH_VOLTAGE;
    }

    /** One gate for all callers, so a future second consumer cannot forget the check. */
    public static boolean loaded() {
        return ModList.get().isLoaded("ae2lt");
    }

    /** Answers null when ae2lt is absent; callers must treat that as "no matrix possible". */
    public static List<AEKey> keysIfLoaded() {
        if (!loaded()) {
            Prototype1201.LOGGER.debug("ae2lt absent; lightning self-supply keys unavailable");
            return List.of();
        }
        return keys();
    }
}
