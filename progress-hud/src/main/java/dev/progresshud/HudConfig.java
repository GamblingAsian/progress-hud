package dev.progresshud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class HudConfig {
    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 2.0f;
    public static final int MIN_MESSAGE_SECONDS = 1;
    public static final int MAX_MESSAGE_SECONDS = 15;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("progress-hud.json");

    public boolean enabled = true;
    public int x = 10;
    public int y = 10;
    public float scale = 0.85f;
    /** 0 is fully see-through, 1 is solid black. */
    public float backgroundOpacity = 0.0f;
    /** How long the completed message stays up. */
    public int messageSeconds = 5;
    /** For the completed sound. 0 is off, 1 is full. */
    public float soundVolume = 1.0f;
    public boolean showMines = true;
    public boolean showRewards = true;
    /** Blocks/Min and ETA. */
    public boolean showRate = true;
    /** The "2 maps ready to claim" line. */
    public boolean showClaims = true;

    public static HudConfig load() {
        HudConfig config = null;
        if (Files.exists(FILE)) {
            try {
                config = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), HudConfig.class);
            } catch (IOException | RuntimeException e) {
                // Keep the broken file so the user can fix it; run on defaults.
                System.err.println("[progresshud] Could not read " + FILE + ": " + e.getMessage());
                return new HudConfig();
            }
        }
        if (config == null) {
            config = new HudConfig();
            config.save();
        }
        config.scale = Math.clamp(config.scale, MIN_SCALE, MAX_SCALE);
        config.messageSeconds = Math.clamp(config.messageSeconds, MIN_MESSAGE_SECONDS, MAX_MESSAGE_SECONDS);
        config.soundVolume = Math.clamp(config.soundVolume, 0f, 1f);
        return config;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[progresshud] Could not save " + FILE + ": " + e.getMessage());
        }
    }
}
