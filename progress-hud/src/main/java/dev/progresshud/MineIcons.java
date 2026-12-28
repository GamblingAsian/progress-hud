package dev.progresshud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;

/**
 * Which character stands for which mine letter. The server's resource pack numbers its icons
 * automatically, so any pack update can move them. That is why they are read from the pack in use.
 */
final class MineIcons {
    private static final Identifier FONT = Identifier.fromNamespaceAndPath("nexo", "font/glyphs.json");
    private static final String TEXTURE = "ranks/prison_ranks.png";

    private static PackResources source;
    private static Map<Character, Character> letters = Map.of();

    private MineIcons() {
    }

    /** Empty if the pack has no mine icons. */
    static Map<Character, Character> letters() {
        var font = Minecraft.getInstance().getResourceManager().getResource(FONT).orElse(null);
        PackResources current = font == null ? null : font.source();
        // Every resource reload opens the packs again, so this is a new object after each one.
        if (current != source) {
            source = current;
            letters = Map.of();
            if (font != null) {
                try (Reader reader = font.openAsReader()) {
                    letters = read(reader);
                } catch (Exception e) {
                    System.err.println("[progresshud] Could not read the mine icons: " + e);
                }
            }
        }
        return letters;
    }

    /** Finds the A to Z sheets in a font file. The pack has one for each size the icons are drawn at. */
    static Map<Character, Character> read(Reader font) {
        Map<Character, Character> found = new HashMap<>();
        for (JsonElement element : JsonParser.parseReader(font).getAsJsonObject().getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            if (!provider.has("file") || !provider.has("chars") || !provider.get("file").getAsString().endsWith(TEXTURE)) {
                continue;
            }
            StringBuilder icons = new StringBuilder();
            provider.getAsJsonArray("chars").forEach(row -> icons.append(row.getAsString()));
            for (int i = 0; icons.length() == 26 && i < 26; i++) {
                found.put(icons.charAt(i), (char) ('A' + i));
            }
        }
        return Map.copyOf(found);
    }
}
