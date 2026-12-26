package dev.progresshud;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure text logic with no Minecraft imports, so it can be tested on its own. */
public final class ProgressLines {
    private static final Pattern ASCII_ALNUM = Pattern.compile("[A-Za-z0-9]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern WORD = Pattern.compile("[A-Z]{2,}");

    private static final Pattern PERCENT = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*%");

    /** A one-line form such as "26/2,700 BLOCKS". Anchored, so reward counts like "Bag (3/3)" do not match. */
    private static final Pattern COMPACT =
            Pattern.compile("^[^A-Z0-9]*[0-9][0-9,]*\\s*/\\s*[0-9][0-9,]*[^A-Z0-9(%]*[A-Z]{2,}");

    /** Unicode "small capital" letters some servers use, in A-Z order (X has none). */
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private ProgressLines() {
    }

    /** Upper-cases a line and turns small capitals into ordinary letters, for matching only. */
    public static String normalize(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int index = SMALL_CAPS.indexOf(c);
            out.append(index >= 0 ? (char) ('A' + index) : c);
        }
        return out.toString().toUpperCase(Locale.ROOT);
    }

    /**
     * Returns the index of the "percentage" line of a percentage / bar / count block, or -1.
     * The count line must be numbers only, so a reward line such as "+50% bonus"
     * followed by a divider and then "BLOCKS 82%" is not picked up.
     * Input lines must already have legacy formatting codes removed.
     */
    public static int find(List<String> lines) {
        for (int i = 0; i + 2 < lines.size(); i++) {
            String count = normalize(lines.get(i + 2));
            if (lines.get(i).contains("%")
                    // The bar may be glyphs or styled spaces, but never ordinary letters or digits.
                    && !ASCII_ALNUM.matcher(normalize(lines.get(i + 1))).find()
                    && DIGIT.matcher(count).find()
                    && !count.contains("%")
                    && !WORD.matcher(count).find()) {
                return i;
            }
        }
        return -1;
    }

    /** Returns the index of a one-line "current/target THING" progress line, or -1. */
    public static int findCompact(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (COMPACT.matcher(normalize(lines.get(i))).find()) {
                return i;
            }
        }
        return -1;
    }

    /** The server draws mine icons as 26 consecutive characters: U+A8F2 is A, U+A90B is Z. */
    private static final char ICON_A = '\uA8F2';

    /** The mine letters after "MINES:", spaced out, from either icons or ordinary text. */
    public static String mineLetters(String line) {
        String text = normalize(line);
        StringBuilder letters = new StringBuilder();
        for (char c : text.substring(text.indexOf(':') + 1).toCharArray()) {
            char letter = c >= ICON_A && c < ICON_A + 26 ? (char) ('A' + c - ICON_A) : c;
            if (letter >= 'A' && letter <= 'Z') {
                if (!letters.isEmpty()) {
                    letters.append(' ');
                }
                letters.append(letter);
            }
        }
        return letters.toString();
    }

    /** True if the percentage line reads 100% or more. */
    public static boolean isComplete(String percentLine) {
        Matcher m = PERCENT.matcher(percentLine);
        return m.find() && Double.parseDouble(m.group(1)) >= 100;
    }

    /** Returns the index of the "MINES: ..." line, or -1. */
    public static int findMines(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (normalize(lines.get(i)).strip().startsWith("MINES:")) {
                return i;
            }
        }
        return -1;
    }
}
