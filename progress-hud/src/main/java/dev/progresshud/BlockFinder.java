package dev.progresshud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Which mines have a block, and which have the most of it. The data is made by scripts/mines.py from the wiki.
 * No Minecraft imports, so it can be tested on its own.
 */
public final class BlockFinder {
    private static final String FILE = "/progresshud/mines.json";
    private static final List<String> RARITIES = List.of("Common", "Uncommon", "Rare", "Ultra Rare");
    /**
     * Percent of a mine that all its blocks of one rarity make up together. The wiki doesn't state these.
     * They are worked out from the average prices that it gives, as scripts/mines.py explains.
     */
    private static final double[] SHARES = {70, 25, 4.5, 0.5};
    /** Only Elder Treasure Maps ask for one kind of block. */
    private static final String ELDER_MAP = "ELDER TREASURE MAP";

    /** The price is such as "2 to 4", or empty. The item is a Minecraft id, or empty for the server's own blocks. */
    public record Block(String id, String name, String price, String item) {
    }

    /** The letter is empty for mines outside A to Z. */
    private record Mine(String name, String letter, String access, boolean sure, List<String> blocks, List<Integer> rarities) {
        String title() {
            return letter.isEmpty() ? name : letter + " · " + name;
        }
    }

    /**
     * One mine that has the block. Mines with equal shares have the same place.
     *
     * @param sure false if the wiki's prices don't confirm the share for this mine
     */
    public record Result(int place, String mine, String access, String rarity, double share, boolean sure) {
        /** Such as "12.5%", or "~12.5%" for a mine whose share is less certain. */
        public String percent() {
            BigDecimal rounded = BigDecimal.valueOf(share).setScale(share < 10 ? 2 : 1, RoundingMode.HALF_UP);
            return (sure ? "" : "~") + rounded.stripTrailingZeros().toPlainString() + "%";
        }
    }

    private final List<Block> blocks = new ArrayList<>();
    private final List<Mine> mines = new ArrayList<>();

    /** Without data the finder is empty, so a broken file can't stop the game. */
    public static BlockFinder load() {
        try (InputStream in = BlockFinder.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IOException("not in the jar");
            }
            return new BlockFinder(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            System.err.println("[progresshud] Could not read " + FILE + ": " + e.getMessage());
            return new BlockFinder(new JsonObject());
        }
    }

    private BlockFinder(JsonObject data) {
        for (JsonElement element : list(data, "blocks")) {
            JsonObject json = element.getAsJsonObject();
            blocks.add(new Block(text(json, "id"), text(json, "name"), text(json, "price"), text(json, "item")));
        }
        for (JsonElement element : list(data, "mines")) {
            JsonObject json = element.getAsJsonObject();
            List<String> ids = new ArrayList<>();
            List<Integer> rarities = new ArrayList<>();
            for (JsonElement block : list(json, "blocks")) {
                ids.add(block.getAsJsonArray().get(0).getAsString());
                rarities.add(block.getAsJsonArray().get(1).getAsInt());
            }
            mines.add(new Mine(text(json, "name"), text(json, "letter"), text(json, "access"),
                    json.get("sure").getAsBoolean(), ids, rarities));
        }
    }

    private static JsonArray list(JsonObject json, String key) {
        return json.has(key) ? json.getAsJsonArray(key) : new JsonArray();
    }

    private static String text(JsonObject json, String key) {
        return json.get(key).getAsString();
    }

    /** Blocks whose name has every typed word in it. Names that start with the typed text come first. */
    public List<Block> search(String typed) {
        String query = typed.strip().toLowerCase(Locale.ROOT);
        List<String> words = Arrays.asList(query.split("\\s+"));
        return blocks.stream()
                // The id finds "iron block" too, which the wiki calls Block of Iron.
                .filter(block -> words.stream().allMatch((block.name() + " " + block.id().replace('_', ' ')).toLowerCase(Locale.ROOT)::contains))
                .sorted(Comparator.comparing(block -> !block.name().toLowerCase(Locale.ROOT).startsWith(query)))
                .toList();
    }

    /** Every mine that has the block, most of it first. Equal ones stay in order: A to Z, then the others by name. */
    public List<Result> minesWith(Block block) {
        List<Result> found = new ArrayList<>();
        for (Mine mine : mines) {
            int index = mine.blocks().indexOf(block.id());
            if (index >= 0) {
                int rarity = mine.rarities().get(index);
                long sharing = mine.rarities().stream().filter(other -> other == rarity).count();
                found.add(new Result(0, mine.title(), mine.access(), RARITIES.get(rarity), SHARES[rarity] / sharing, mine.sure()));
            }
        }
        found.sort(Comparator.comparingDouble(Result::share).reversed());
        List<Result> placed = new ArrayList<>(found.size());
        for (int i = 0; i < found.size(); i++) {
            Result r = found.get(i);
            int place = i > 0 && r.share() == found.get(i - 1).share() ? placed.getLast().place() : i + 1;
            placed.add(new Result(place, r.mine(), r.access(), r.rarity(), r.share(), r.sure()));
        }
        return placed;
    }

    /** The name of the one block that an Elder Treasure Map asks for, or "" if that isn't clear from its text. */
    public String blockOnMap(String title, List<String> lore) {
        if (!ProgressLines.normalize(title).contains(ELDER_MAP)) {
            return "";
        }
        String text = ProgressLines.normalize(String.join("\n", lore));
        String found = "";
        // Longest first, so that "Mossy Cobblestone" isn't also read as "Cobblestone".
        for (Block block : blocks.stream().sorted(Comparator.comparingInt((Block b) -> b.name().length()).reversed()).toList()) {
            String without = text.replaceAll("\\b" + block.name().toUpperCase(Locale.ROOT) + "\\b", "");
            if (!without.equals(text)) {
                if (!found.isEmpty()) {
                    return "";
                }
                found = block.name();
                text = without;
            }
        }
        return found;
    }
}
