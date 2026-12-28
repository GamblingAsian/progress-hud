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

    /** A one-line form such as "26/2,700 BLOCKS". Anchored, so reward counts like "Bag (3/3)" do not match. */
    private static final Pattern COMPACT =
            Pattern.compile("^[^A-Z0-9]*[0-9][0-9,]*\\s*/\\s*[0-9][0-9,]*[^A-Z0-9(%]*[A-Z]{2,}");

    /** Unicode "small capital" letters some servers use, in A-Z order (X has none). */
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    /** The server's chat notices. No colon may come first, so players quoting one in chat are ignored. */
    private static final Pattern NOTICE = Pattern.compile(
            "^[^:]*?\\bYOUR\\b(.{0,80}?)\\b(?:(TREASURE MAP) IS READY|(MINING CONTRACT) IS COMPLETE)\\b");

    /** Icons in a message can read as "[...]" or as symbols, neither of which is part of a name. */
    private static final Pattern BRACKETED = Pattern.compile("\\[[^\\]]*\\]");
    private static final Pattern NOT_NAME = Pattern.compile("[^A-Z'\u2019 -]+");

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

    /**
     * The name of the map or contract, such as "Scholar's Mining Contract", if this chat message says
     * it is finished; else null.
     */
    public static String completedName(String message) {
        Matcher m = NOTICE.matcher(BRACKETED.matcher(normalize(message)).replaceAll(" "));
        if (!m.find()) {
            return null;
        }
        String kind = m.group(2) != null ? m.group(2) : m.group(3);
        StringBuilder name = new StringBuilder();
        for (String word : (NOT_NAME.matcher(m.group(1)).replaceAll(" ") + " " + kind).strip().split(" +")) {
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return name.toString();
    }

    private static final Pattern COUNTS =
            Pattern.compile("([0-9][0-9,]*)\\s*/\\s*([0-9][0-9,]*)[^A-Z0-9(%]*([A-Z]{2,})");

    /**
     * Works out a line such as "BLOCKS 0.9%" for a one-line "27/2,850 BLOCKS" item, or null if it cannot.
     * Rounded down, so it never reads 100% before the count is reached.
     */
    public static String percentLine(String compactLine) {
        Matcher m = COUNTS.matcher(normalize(compactLine));
        if (!m.find()) {
            return null;
        }
        long current = Long.parseLong(m.group(1).replace(",", ""));
        long target = Long.parseLong(m.group(2).replace(",", ""));
        if (target <= 0) {
            return null;
        }
        long tenths = Math.min(current, target) * 1000 / target;
        String percent = tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
        return m.group(3) + " " + percent + "%";
    }

    private static final Pattern CLAIM = Pattern.compile("\\bRIGHT.?CLICK\\b.{0,10}\\bTO CLAIM\\b");

    /** True if the lore has the "Right-click to claim" line of a finished map or contract. */
    public static boolean saysClaim(List<String> lines) {
        return lines.stream().anyMatch(line -> CLAIM.matcher(normalize(line)).find());
    }

    /** Such as "2 maps ready to claim". */
    public static String claimLine(int count, String thing) {
        return count + " " + thing + (count == 1 ? "" : "s") + " ready to claim";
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
