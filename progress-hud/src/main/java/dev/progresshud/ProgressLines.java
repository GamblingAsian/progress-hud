package dev.progresshud;

import java.util.List;
import java.util.regex.Pattern;

/** Pure text logic with no Minecraft imports, so it can be tested on its own. */
public final class ProgressLines {
    private static final Pattern ASCII_WORD = Pattern.compile("[A-Za-z0-9]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");

    private ProgressLines() {
    }

    /**
     * Returns the index of the "percentage" line of a percentage / bar / count block, or -1.
     * The bar and count checks stop a reward line such as "+10% XP" from being picked up.
     * Input lines must already have legacy formatting codes removed.
     */
    public static int find(List<String> lines) {
        for (int i = 0; i + 2 < lines.size(); i++) {
            String bar = lines.get(i + 1);
            if (lines.get(i).contains("%")
                    && !bar.isBlank()
                    && !ASCII_WORD.matcher(bar).find()
                    && DIGIT.matcher(lines.get(i + 2)).find()) {
                return i;
            }
        }
        return -1;
    }
}
