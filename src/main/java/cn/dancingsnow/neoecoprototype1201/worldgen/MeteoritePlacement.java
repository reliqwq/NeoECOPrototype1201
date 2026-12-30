package cn.dancingsnow.neoecoprototype1201.worldgen;

/**
 * Where a floating comet may be placed, written without touching a Minecraft type.
 *
 * <p>The decision lives here so it can be reasoned about without the structure class; the structure itself
 * stays a thin caller.
 */
public final class MeteoritePlacement {
    private MeteoritePlacement() {
    }

    public static boolean wantsComet(boolean enabled, int radius, int centerY,
                                     int minBuildHeight, int maxBuildHeight) {
        return enabled
                && centerY + radius < maxBuildHeight
                && centerY - radius > minBuildHeight;
    }
}
