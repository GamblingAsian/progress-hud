package dev.progresshud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Spots a treasure map going from unfinished to finished. No Minecraft imports, so it can be tested.
 * Maps are matched by name, not slot, so moving one around does not count as finishing it.
 */
public final class CompletionWatcher {
    /** One map seen in a scan. */
    public record Seen(String name, boolean finished) {
    }

    /** Name to {unfinished, finished} counts from the previous scan. */
    private Map<String, int[]> last = new HashMap<>();

    /** Returns the names of the maps that finished since the previous scan. */
    public List<String> update(List<Seen> maps) {
        Map<String, int[]> now = new HashMap<>();
        for (Seen map : maps) {
            now.computeIfAbsent(map.name(), key -> new int[2])[map.finished() ? 1 : 0]++;
        }
        List<String> completed = new ArrayList<>();
        now.forEach((name, counts) -> {
            int[] before = last.get(name);
            if (before == null) {
                return;
            }
            int finished = Math.min(before[0] - counts[0], counts[1] - before[1]);
            for (int i = 0; i < finished; i++) {
                completed.add(name);
            }
        });
        last = now;
        return completed;
    }

    public void reset() {
        last.clear();
    }
}
