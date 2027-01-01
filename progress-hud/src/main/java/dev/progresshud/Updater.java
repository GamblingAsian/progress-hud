package dev.progresshud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Gets new versions from the GitHub releases of the mod's repo. A download is kept in memory
 * and written over the mod jar when the game closes, because the jar is in use until then.
 */
public final class Updater {
    private static final String MOD_ID = "progresshud";
    private static final String LATEST = "https://api.github.com/repos/GamblingAsian/progress-hud/releases/latest";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** config/progress-hud-update.json. The token is only needed while the repo is private. */
    static final class Settings {
        boolean autoUpdate = true;
        String token = "";
    }

    String latestUrl = LATEST;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile byte[] pending;
    private volatile String pendingVersion;
    private boolean hooked;

    static Settings settings() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("progress-hud-update.json");
        try {
            if (Files.exists(file)) {
                Settings settings = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Settings.class);
                if (settings != null) {
                    return settings;
                }
            } else {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(new Settings()), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[progresshud] Could not read " + file + ": " + e.getMessage());
        }
        return new Settings();
    }

    /** Changes the setting and keeps the rest of the file. */
    static void setAutoUpdate(boolean on) {
        Settings settings = settings();
        settings.autoUpdate = on;
        Path file = FabricLoader.getInstance().getConfigDir().resolve("progress-hud-update.json");
        try {
            Files.writeString(file, GSON.toJson(settings), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[progresshud] Could not save " + file + ": " + e.getMessage());
        }
    }

    /**
     * Checks in the background and downloads a newer version if there is one.
     * The listener gets a message and whether it reports a finished download; it runs off the game thread.
     */
    public void check(BiConsumer<String, Boolean> listener) {
        if (!busy.compareAndSet(false, true)) {
            listener.accept("Already checking for an update.", false);
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                run(listener);
            } catch (Exception e) {
                System.err.println("[progresshud] Update failed: " + e);
                listener.accept("Update failed: " + e.getMessage(), false);
            } finally {
                busy.set(false);
            }
        }, "progresshud-updater");
        thread.setDaemon(true);
        thread.start();
    }

    private void run(BiConsumer<String, Boolean> listener) throws Exception {
        var mod = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow();
        String current = mod.getMetadata().getVersion().getFriendlyString();
        Path jar = mod.getOrigin().getPaths().getFirst();
        if (!jar.toString().endsWith(".jar")) {
            listener.accept("Cannot update: the mod is not running from a jar.", false);
            return;
        }
        String token = settings().token;

        HttpResponse<byte[]> response = get(latestUrl, "application/vnd.github+json", token);
        if (response.statusCode() == 404 || response.statusCode() == 401) {
            listener.accept("No release found. If the repo is private, check the token in config/progress-hud-update.json.", false);
            return;
        }
        require(response);
        JsonObject release = JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8)).getAsJsonObject();
        String latest = release.get("tag_name").getAsString().replaceFirst("^v", "");
        if (!newer(latest, current)) {
            listener.accept("Progress HUD is up to date (" + current + ").", false);
            return;
        }
        if (latest.equals(pendingVersion)) {
            listener.accept("Progress HUD " + latest + " is ready. Restart Minecraft to install.", true);
            return;
        }

        JsonObject asset = null;
        for (JsonElement element : release.getAsJsonArray("assets")) {
            if (element.getAsJsonObject().get("name").getAsString().endsWith(".jar")) {
                asset = element.getAsJsonObject();
                break;
            }
        }
        if (asset == null) {
            listener.accept("Release " + latest + " has no jar.", false);
            return;
        }
        HttpResponse<byte[]> download = get(asset.get("url").getAsString(), "application/octet-stream", token);
        require(download);
        byte[] bytes = download.body();
        verify(bytes, latest, asset.get("digest"));

        pending = bytes;
        pendingVersion = latest;
        hook(jar);
        listener.accept("Progress HUD " + latest + " downloaded. Restart Minecraft to install.", true);
    }

    /** Redirects are followed by hand so the token is never sent to another host. */
    private HttpResponse<byte[]> get(String url, String accept, String token) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        String host = uri.getHost();
        for (int hop = 0; hop < 5; hop++) {
            HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
                    .header("Accept", accept).header("User-Agent", "progress-hud");
            if (token != null && !token.isBlank() && host.equals(uri.getHost())) {
                request.header("Authorization", "Bearer " + token.strip());
            }
            HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() / 100 != 3) {
                return response;
            }
            uri = uri.resolve(response.headers().firstValue("location").orElseThrow());
        }
        throw new IOException("too many redirects");
    }

    private static void require(HttpResponse<?> response) throws IOException {
        if (response.statusCode() != 200) {
            throw new IOException("GitHub answered " + response.statusCode());
        }
    }

    /** True if version a is higher than b, comparing the dot-separated numbers. */
    static boolean newer(String a, String b) {
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int x = i < left.length ? Integer.parseInt(left[i]) : 0;
            int y = i < right.length ? Integer.parseInt(right[i]) : 0;
            if (x != y) {
                return x > y;
            }
        }
        return false;
    }

    /** Refuses a damaged download or a jar that is not this mod at the expected version. */
    private static void verify(byte[] jar, String version, JsonElement digest) throws Exception {
        if (digest != null && !digest.isJsonNull()) {
            String actual = "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jar));
            if (!actual.equals(digest.getAsString())) {
                throw new IOException("the download is damaged");
            }
        }
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.getName().equals("fabric.mod.json")) {
                    continue;
                }
                JsonObject json = JsonParser.parseReader(new InputStreamReader(zip, StandardCharsets.UTF_8)).getAsJsonObject();
                if (json.get("id").getAsString().equals(MOD_ID) && json.get("version").getAsString().equals(version)) {
                    requireThisMinecraft(json, version);
                    return;
                }
                break;
            }
        }
        throw new IOException("the download is not Progress HUD " + version);
    }

    /** Installing a build for another Minecraft version would stop the game from starting. */
    private static void requireThisMinecraft(JsonObject json, String version) throws Exception {
        String wanted = json.getAsJsonObject("depends").get("minecraft").getAsString();
        var running = FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion();
        if (!VersionPredicate.parse(wanted).test(running)) {
            throw new IOException(version + " needs Minecraft " + wanted + ", and this is " + running.getFriendlyString());
        }
    }

    private synchronized void hook(Path jar) {
        if (!hooked) {
            hooked = true;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> install(jar)));
        }
    }

    void install(Path jar) {
        byte[] bytes = pending;
        try {
            Path temp = jar.resolveSibling(jar.getFileName() + ".update");
            Files.write(temp, bytes);
            try {
                Files.move(temp, jar, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException locked) {
                // Windows will not replace an open jar, but does allow rewriting its contents.
                Files.write(jar, bytes);
                Files.delete(temp);
            }
        } catch (IOException e) {
            System.err.println("[progresshud] Could not install the update: " + e);
        }
    }
}
