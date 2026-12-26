package dev.progresshud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides which contract and which map are active. No Minecraft imports, so it can be tested on its own.
 * The first unfinished item of each kind (in slot order) is assumed active, until another
 * item of that kind is seen gaining progress.
 */
public final class ActiveTracker {
    private static final Pattern NUMBER = Pattern.compile("[0-9][0-9,]*");

    /** One tracked item. The signature identifies it apart from its current count. */
    public record Entry(int slot, String kind, String signature, long current, long target) {
        boolean finished() {
            return target > 0 && current >= target;
        }
    }

    private final Map<Integer, Entry> last = new HashMap<>();
    /** Kind to the item last seen gaining progress. */
    private final Map<String, Entry> confirmed = new HashMap<>();

    /** Reads {current, target} from a count line; {0, 0} if it cannot. */
    public static long[] counts(String line) {
        List<Long> found = new ArrayList<>(2);
        Matcher matcher = NUMBER.matcher(line);
        while (matcher.find()) {
            String digits = matcher.group().replace(",", "");
            if (digits.length() <= 18) {
                found.add(Long.parseLong(digits));
            }
        }
        return found.size() < 2 ? new long[]{0, 0} : new long[]{found.getFirst(), found.getLast()};
    }

    /** Takes entries in slot order and returns the slots that are active. */
    public Set<Integer> update(List<Entry> entries) {
        for (Entry entry : entries) {
            Entry before = last.get(entry.slot());
            if (before != null && sameItem(before, entry) && entry.current() > before.current()) {
                confirmed.put(entry.kind(), entry);
            }
        }
        last.clear();
        entries.forEach(entry -> last.put(entry.slot(), entry));

        // Forget a confirmed item once it has moved, gone or finished.
        confirmed.values().removeIf(chosen -> {
            Entry now = last.get(chosen.slot());
            return now == null || !sameItem(chosen, now) || now.finished();
        });

        Set<Integer> active = new HashSet<>();
        Set<String> done = new HashSet<>();
        confirmed.forEach((kind, chosen) -> {
            active.add(chosen.slot());
            done.add(kind);
        });
        for (Entry entry : entries) {
            if (!entry.finished() && done.add(entry.kind())) {
                active.add(entry.slot());
            }
        }
        return active;
    }

    public void reset() {
        last.clear();
        confirmed.clear();
    }

    private static boolean sameItem(Entry a, Entry b) {
        return a.kind().equals(b.kind()) && a.signature().equals(b.signature());
    }
}
