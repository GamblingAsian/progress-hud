package io.github.miningxphud;

import io.github.miningxphud.core.XPParser;

/** Reads Mining XP HUD's package-private state. */
public final class MiningPeek {
    private MiningPeek() {
    }

    public static XPParser.Reading latest() {
        return MiningXPHudClient.TRACKER.latest();
    }

    public static double rate() {
        return MiningXPHudClient.TRACKER.xpPerHour(System.currentTimeMillis(), 600_000);
    }

    public static long sessionXp() {
        return MiningXPHudClient.SESSION.xp();
    }

    public static boolean ready() {
        return MiningXPHudClient.readyToPrestige();
    }

    public static HUDConfig config() {
        return MiningXPHudClient.config;
    }
}
