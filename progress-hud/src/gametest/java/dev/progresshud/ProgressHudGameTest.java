package dev.progresshud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs the mod in the real client. The local server stands in for Minebounds' items and chat lines. */
public final class ProgressHudGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("progresshud-gametest");

    private ClientGameTestContext context;
    private TestSingleplayerContext world;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        try (TestSingleplayerContext created = context.worldBuilder().create()) {
            world = created;
            created.getConnection().waitForChunksRender();
            server("time set day");
            progress();
            finder();
        }
        context.waitTicks(5);
        check("cards cleared after disconnect", cards().isEmpty());
    }

    private void progress() {
        contract("hotbar.1", "Scholar's", 1030);
        map("hotbar.2", 400);
        sleep(700);
        check("contract card", card("SCHOLAR'S").contains("BLOCKS 36%") && card("SCHOLAR'S").contains("MINES: A B M"));
        check("reward line", card("SCHOLAR'S").contains("20,600 XP"));
        check("map card", card("TREASURE MAP").contains("400"));
        server("item replace entity @a hotbar.3 with paper[custom_name=\"Jeweller's Mining Contract\","
                + "lore=[\"12,000 Gems\",\"27/2,850 ʙʟᴏᴄᴋꜱ\"]]");
        sleep(700);
        check("one-line contract gets a percentage", card("JEWELLER'S").contains("BLOCKS 0.9%"));
        check("first contract is active", card("SCHOLAR'S").contains("Active") && !card("JEWELLER'S").contains("Active"));

        // 10 blocks a second is 600 a minute.
        for (int i = 1; i <= 10; i++) {
            contract("hotbar.1", "Scholar's", 1030 + i * 10);
            sleep(1_000);
        }
        Matcher rate = Pattern.compile("Blocks/Min: ([0-9,]+) \\| ETA: (\\S+)").matcher(card("SCHOLAR'S"));
        boolean found = rate.find();
        int blocks = found ? Integer.parseInt(rate.group(1).replace(",", "")) : -1;
        check("Blocks/Min near 600, got " + blocks, blocks > 450 && blocks < 750);
        context.takeScreenshot("cards");

        server("item replace entity @a hotbar.4 with filled_map[custom_name=\"Standard Treasure Map\","
                + "lore=[\"→ ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴄʟᴀɪᴍ\"]]");
        sleep(700);
        check("ready to claim line", card("1 MAP READY TO CLAIM").length() > 0);
        server("tellraw @a \"! Your \uE123 Scholar's Mining Contract is complete. Right-click it to claim 20,600 XP.\"");
        sleep(500);
        context.takeScreenshot("completed");
        sleep(5_500);
        server("tellraw @a \"Bob: your scholar's mining contract is complete\"");
        sleep(500);
        context.takeScreenshot("quoted-by-a-player");

        key(InputConstants.KEY_J);
        context.waitForScreen(HudEditScreen.class);
        clearChat();
        drag(20, 20, 120, 70);
        context.getInput().scroll(1);
        context.waitTicks(3);
        context.takeScreenshot("move");
        context.clickScreenButton("screen.progresshud.settings");
        context.waitForScreen(HudSettingsScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("settings");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(HudEditScreen.class);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);
        JsonObject saved = json("progress-hud.json");
        check("moved and resized, saved " + saved.get("x") + "," + saved.get("y") + " x" + saved.get("scale"),
                Math.abs(saved.get("x").getAsInt() - 110) <= 2 && Math.abs(saved.get("y").getAsInt() - 60) <= 2
                        && saved.get("scale").getAsFloat() == 0.9f);
        key(InputConstants.KEY_H);
        check("H hides the HUD", !json("progress-hud.json").get("enabled").getAsBoolean());
        key(InputConstants.KEY_H);
        check("H shows it again", json("progress-hud.json").get("enabled").getAsBoolean());
    }

    private void finder() {
        List<String> sameKey = context.computeOnClient(client -> Arrays.stream(client.options.keyMappings)
                .filter(key -> key.getDefaultKey().getValue() == InputConstants.KEY_M && !key.getName().startsWith("key.debug."))
                .map(KeyMapping::getName).toList());
        check("M is free: " + sameKey, sameKey.equals(List.of("key.progresshud.finder")));
        check("every block has an icon or is the server's own", context.computeOnClient(client -> BlockFinderScreen.finder().search("")
                .stream().filter(block -> !block.item().isEmpty()).allMatch(block -> BuiltInRegistries.ITEM
                        .getOptional(Identifier.tryParse(block.item())).filter(item -> item != Items.AIR).isPresent())));

        key(InputConstants.KEY_M);
        context.waitForScreen(BlockFinderScreen.class);
        check("nothing chosen at first", chosen().isEmpty());
        context.takeScreenshot("finder-empty");
        context.getInput().typeChars("blackst");
        context.waitTicks(3);
        check("typing chooses the first match, got " + chosen(), chosen().equals("Blackstone"));
        context.takeScreenshot("finder");
        // The second row of the list. The panel is 420 wide at most.
        double[] row = context.computeOnClient(client -> {
            double scale = client.getWindow().getGuiScale();
            int width = client.getWindow().getGuiScaledWidth();
            int height = client.getWindow().getGuiScaledHeight();
            return new double[]{((width - Math.min(width - 12, 420)) / 2 + 30) * scale, (Math.max(6, (height - 300) / 2) + 28 + 27) * scale};
        });
        context.getInput().setCursorPos(row[0], row[1]);
        context.waitTick();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        check("clicking chooses a block, got " + chosen(), chosen().equals("Gilded Blackstone"));
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);

        server("item replace entity @a hotbar.5 with filled_map[custom_name=\"Elder Treasure Map\","
                + "lore=[\"ᴅɪᴀᴍᴏɴᴅ ᴏʀᴇ 4%\",\"■□□□□□□□□□\",\"40 1,000\"]]");
        sleep(700);
        key(InputConstants.KEY_M);
        context.waitForScreen(BlockFinderScreen.class);
        check("opens on the Elder map's block, got " + chosen(), chosen().equals("Diamond Ore"));
        context.waitTicks(3);
        context.takeScreenshot("finder-many-mines");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);

        context.runOnClient(client -> {
            client.options.guiScale().set(4);
            client.resizeGui();
        });
        context.getInput().pressKey(InputConstants.KEY_T);
        context.waitForScreen(ChatScreen.class);
        context.getInput().typeChars("/findblock cobalt");
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        context.waitForScreen(BlockFinderScreen.class);
        check("/findblock opens the block, got " + chosen(), chosen().equals("Cobalt"));
        context.waitTicks(3);
        context.takeScreenshot("finder-command-big-gui");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);
    }

    private String chosen() {
        return context.computeOnClient(client -> client.gui.screen() instanceof BlockFinderScreen screen && screen.chosen() != null
                ? screen.chosen().name() : "");
    }

    /** The mine icons come from the test's own nexo font, which starts them at A900 rather than where the server does. */
    private void contract(String slot, String kind, int blocks) {
        server("item replace entity @a " + slot + " with paper[custom_name={text:\"" + kind + " Mining Contract\","
                + "color:\"gold\",italic:false},lore=[\"20,600 XP\",\"\",\"BLOCKS " + blocks * 100 / 2850
                + "%\",\"■■■■□□□□□□\",\"" + String.format("%,d", blocks) + " 2,850\",\"MINES: \uA900 \uA901 \uA90C\"]]");
    }

    private void map(String slot, int blocks) {
        server("item replace entity @a " + slot + " with filled_map[custom_name={text:\"Luxury Treasure Map\","
                + "color:\"light_purple\",italic:false},lore=[\"BLOCKS " + blocks * 100 / 5000
                + "%\",\"■□□□□□□□□□\",\"" + blocks + " 5,000\"]]");
    }

    /** One string per card, with its lines separated by " | ". */
    private static List<String> cards() {
        return ProgressHudClient.cards().stream().map(card -> card.lines().stream()
                .map(Component::getString).collect(Collectors.joining(" | "))
                + (card.eta() == null ? "" : " | " + card.eta().getString())).toList();
    }

    private static String card(String name) {
        return cards().stream().filter(card -> card.toUpperCase(Locale.ROOT).contains(name))
                .findFirst().orElse("");
    }

    private void drag(double fromX, double fromY, double toX, double toY) {
        double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
        context.getInput().setCursorPos(fromX * scale, fromY * scale);
        context.waitTick();
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
        context.getInput().setCursorPos((fromX + toX) / 2 * scale, (fromY + toY) / 2 * scale);
        context.waitTick();
        context.getInput().setCursorPos(toX * scale, toY * scale);
        context.waitTick();
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
    }

    private void key(int key) {
        context.getInput().pressKey(key);
        context.waitTicks(3);
    }

    private void server(String command) {
        world.getServer().runCommand(command);
    }

    private void clearChat() {
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(false);
            client.gui.toastManager().clear();
        });
    }

    private static JsonObject json(String file) {
        try {
            return JsonParser.parseString(Files.readString(
                    FabricLoader.getInstance().getConfigDir().resolve(file))).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The mod times things with the real clock, which test ticks do not follow. */
    private void sleep(long millis) {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            context.waitTick();
        }
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        LOG.info("[test] {} OK", what);
    }
}
