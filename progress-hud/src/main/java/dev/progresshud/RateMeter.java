package dev.progresshud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.OptionalLong;

/** Blocks per minute from how fast one item's count rises. No Minecraft imports, so it can be tested. */
public final class RateMeter {
    private static final long WINDOW_MS = 60_000;
    /** After this long with no progress, mining has stopped and the next gain starts a fresh reading. */
    private static final long IDLE_MS = 30_000;
    /** Shorter readings jump around too much to show. */
    private static final long MINIMUM_MS = 5_000;

    private record Sample(long time, long count) {
    }

    /** One sample for each time the count went up. */
    private final Deque<Sample> samples = new ArrayDeque<>();
    private String item;
    private long count;

    /**
     * Takes the current count of the item being measured.
     * Returns blocks per minute, 0 after mining stops, or empty while there is too little to go on.
     */
    public OptionalLong update(String itemId, long current, long now) {
        if (!itemId.equals(item) || current < count) {
            reset();
            item = itemId;
        } else if (current > count) {
            if (!samples.isEmpty() && now - samples.getLast().time() > IDLE_MS) {
                samples.clear();
            }
            samples.addLast(new Sample(now, current));
        }
        count = current;

        if (samples.isEmpty()) {
            return OptionalLong.empty();
        }
        if (now - samples.getLast().time() > IDLE_MS) {
            return OptionalLong.of(0);
        }
        while (samples.size() > 1 && now - samples.getFirst().time() > WINDOW_MS) {
            samples.removeFirst();
        }
        Sample first = samples.getFirst();
        long elapsed = now - first.time();
        if (samples.size() < 2 || elapsed < MINIMUM_MS) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(Math.round((current - first.count()) * 60_000.0 / elapsed));
    }

    /** Time left at this rate, such as "1h 05m", "7m 30s" or "45s"; "--" if it cannot be worked out. */
    public static String eta(long remaining, long perMinute) {
        if (perMinute <= 0 || remaining <= 0) {
            return "--";
        }
        long seconds = (long) Math.ceil(remaining * 60.0 / perMinute);
        if (seconds >= 3600) {
            return String.format(Locale.US, "%dh %02dm", seconds / 3600, seconds % 3600 / 60);
        }
        if (seconds >= 60) {
            return String.format(Locale.US, "%dm %02ds", seconds / 60, seconds % 60);
        }
        return seconds + "s";
    }

    public void reset() {
        samples.clear();
        item = null;
        count = 0;
    }
}
