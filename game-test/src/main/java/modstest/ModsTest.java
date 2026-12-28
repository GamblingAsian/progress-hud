package modstest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.progresshud.HudEditScreen;
import dev.progresshud.HudSettingsScreen;
import dev.progresshud.ProgressPeek;
import io.github.miningxphud.HUDConfigScreen;
import io.github.miningxphud.HUDOrderScreen;
import io.github.miningxphud.MiningPeek;
import java.nio.file.Files;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plays with the released jars. The local server stands in for Minebounds: it sends the items, boss bar and
 * chat lines whose format is recorded in the mods' own tests. A failed check does not stop the later ones.
 */
public final class ModsTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("modstest");
    private static final String STATS = "\uF02925 / 25\uF06A100 / 100\uF02141.6%";

    private final List<String> failures = new ArrayList<>();
    /** Server messages that were let through to chat. */
    private final List<String> chat = new CopyOnWriteArrayList<>();
    private ClientGameTestContext context;
    private TestSingleplayerContext world;

    // What the stand-in server answers to /xpinfo.
    private volatile String total;
    private volatile String left;
    private volatile int requests;
    private int popups;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata())
                .filter(mod -> List.of("chargetracker", "miningxphud", "progresshud").contains(mod.getId()))
                .forEach(mod -> LOG.info("[test] LOADED {} {}", mod.getId(), mod.getVersion()));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> chat.add(message.getString()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                dispatcher.register(Commands.literal("xpinfo").executes(command -> {
                    requests++;
                    for (String line : new String[]{"XP Info", "• Total XP: " + total, "• " + left, "",
                            "Melee Lvl 2 · 120/260 XP (140 to go)"}) {
                        command.getSource().sendSystemMessage(Component.literal(line));
                    }
                    return 1;
                })));

        try (TestSingleplayerContext created = context.worldBuilder().create()) {
            world = created;
            created.getConnection().waitForChunksRender();
            server("time set day");
            if ("update".equals(System.getenv("MODS_TEST"))) {
                // Old jars: give the updaters time to download. The workflow looks at the jars afterwards.
                sleep(20_000);
                context.takeScreenshot("update");
                return;
            }
            sleep(3_000);
            context.takeScreenshot("0-joined");
            part("together", this::together);
            part("mining", this::mining);
            part("progress", this::progress);
        }
        part("disconnect", () -> {
            context.waitTicks(5);
            check("mining values cleared", MiningPeek.latest().isEmpty());
            check("progress cards cleared", ProgressPeek.cards().isEmpty());
        });
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " failed: " + String.join("; ", failures));
        }
    }

    private void together() {
        charges(20);
        contract("hotbar.1", "Scholar's", 1030);
        map("hotbar.2", 400);
        server("bossbar add test:hud \"\"");
        server("bossbar set test:hud players @a");
        total = "354,089.50";
        left = "XP to next rank: 17,650.50";
        chat.clear();
        bar("8", "V", "");
        until("automatic /xpinfo after joining", 8_000, () -> MiningPeek.latest().xp() != null);
        sleep(1_500);
        check("three HUDs have data", ProgressPeek.cards().size() == 2 && MiningPeek.latest().xp() != null);
        context.takeScreenshot("1-all-three-default-places");
    }

    private void mining() {
        var reading = MiningPeek.latest();
        LOG.info("[test] reading {}", reading);
        check("XP and target", Long.valueOf(354_089).equals(reading.xp()) && Long.valueOf(371_739).equals(reading.required()));
        check("rank and prestige", "V".equals(reading.rank()) && Integer.valueOf(8).equals(reading.prestige()));
        check("automatic reply kept out of chat", chat.stream().noneMatch(line -> line.contains("Total XP")));
        alone(true);

        sleep(3_500);
        command("xpinfo");
        until("typed /xpinfo is shown", 4_000, () -> chat.stream().anyMatch(line -> line.contains("Total XP")));
        sleep(500);
        context.takeScreenshot("2-mining-xpinfo");

        // 40 XP every 2 seconds is 72,000 an hour.
        long before = MiningPeek.latest().xp();
        long session = MiningPeek.sessionXp();
        for (int i = 0; i < 18; i++) {
            popup("8", "V", 40);
            sleep(2_000);
        }
        check("popups added to XP, got +" + (MiningPeek.latest().xp() - before), MiningPeek.latest().xp() - before == 720);
        check("popups added to session", MiningPeek.sessionXp() - session == 720);
        double rate = MiningPeek.rate();
        check("XP rate near 72k/h, got " + Math.round(rate), rate > 55_000 && rate < 90_000);
        clearChat();
        context.takeScreenshot("3-mining-rate");

        int asked = requests;
        total = "371,800.00";
        left = "XP to next rank: 18,578.00";
        bar("8", "W", "");
        server("tellraw @a \"          You ranked up to W.\"");
        until("refresh after rank-up", 5_000, () -> requests > asked && MiningPeek.latest().xp() == 371_800);
        sleep(500);
        check("new rank", "W".equals(MiningPeek.latest().rank()) && MiningPeek.latest().required() == 390_378);

        key(InputConstants.KEY_K);
        context.waitForScreen(HUDConfigScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("4-mining-settings");
        drag(MiningPeek.config().x + 10, MiningPeek.config().y + 10, 210, 60);
        check("HUD dragged to " + MiningPeek.config().x + "," + MiningPeek.config().y,
                Math.abs(MiningPeek.config().x - 200) <= 2 && Math.abs(MiningPeek.config().y - 50) <= 2);
        context.clickScreenButton("Lines: order, show, hide");
        context.waitForScreen(HUDOrderScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("5-mining-lines");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(HUDConfigScreen.class);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(null);
        check("position saved", json("miningxphud.json").get("x").getAsInt() == MiningPeek.config().x);
        key(InputConstants.KEY_N);
        check("N hides the HUD", !MiningPeek.config().enabled);
        key(InputConstants.KEY_N);
        check("N shows it again", MiningPeek.config().enabled);

        sleep(3_500);
        total = "447,970.00";
        left = "XP to prestige: 7.00";
        bar("8", "Z", "");
        command("xpinfo");
        until("rank Z reply", 4_000, () -> MiningPeek.latest().xp() == 447_970);
        check("not ready at 447,970", !MiningPeek.ready());
        popup("8", "Z", 10);
        until("ready to prestige", 2_000, MiningPeek::ready);
        sleep(500);
        context.takeScreenshot("6-mining-prestige-ready");

        // The server still sends the old total at first, so the mod must ask again.
        int askedBefore = requests;
        bar("9", "A", "");
        until("asked after prestige", 5_000, () -> requests > askedBefore);
        total = "20.00";
        left = "XP to next rank: 17,370.00";
        until("new run after a late server total", 12_000, () -> Long.valueOf(20).equals(MiningPeek.latest().xp()));
        check("prestige 9 A", Integer.valueOf(9).equals(MiningPeek.latest().prestige()) && !MiningPeek.ready());
        sleep(500);
        clearChat();
        context.takeScreenshot("7-mining-new-run");
        server("bossbar remove test:hud");
    }

    private void progress() {
        alone(false);
        LOG.info("[test] cards {}", ProgressPeek.cards());
        check("contract card", card("SCHOLAR'S").contains("BLOCKS 36%") && card("SCHOLAR'S").contains("MINES: A B C"));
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
        LOG.info("[test] cards {}", ProgressPeek.cards());
        Matcher rate = Pattern.compile("Blocks/Min: ([0-9,]+) \\| ETA: (\\S+)").matcher(card("SCHOLAR'S"));
        boolean found = rate.find();
        int blocks = found ? Integer.parseInt(rate.group(1).replace(",", "")) : -1;
        check("Blocks/Min near 600, got " + blocks, blocks > 450 && blocks < 750);
        context.takeScreenshot("8-progress-cards");

        server("item replace entity @a hotbar.4 with filled_map[custom_name=\"Standard Treasure Map\","
                + "lore=[\"→ ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴄʟᴀɪᴍ\"]]");
        sleep(700);
        check("ready to claim line", card("1 MAP READY TO CLAIM").length() > 0);
        server("tellraw @a \"! Your \uE123 Scholar's Mining Contract is complete. Right-click it to claim 20,600 XP.\"");
        sleep(500);
        context.takeScreenshot("9-progress-completed");
        sleep(5_500);
        server("tellraw @a \"Bob: your scholar's mining contract is complete\"");
        sleep(500);
        context.takeScreenshot("10-progress-quoted-by-a-player");

        key(InputConstants.KEY_J);
        context.waitForScreen(HudEditScreen.class);
        clearChat();
        drag(20, 20, 120, 70);
        context.getInput().scroll(1);
        context.waitTicks(3);
        context.takeScreenshot("11-progress-move");
        context.clickScreenButton("screen.progresshud.settings");
        context.waitForScreen(HudSettingsScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("12-progress-settings");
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

        // All three again, each in its own place.
        context.runOnClient(client -> {
            MiningPeek.config().x = 4;
            MiningPeek.config().y = 130;
            MiningPeek.config().enabled = true;
        });
        command("chargeinfo toggle");
        command("chargeinfo set position top_right");
        sleep(500);
        clearChat();
        context.takeScreenshot("13-all-three-moved-apart");
    }

    /** Shows only the mining HUD, or only the progress HUD. */
    private void alone(boolean mining) {
        key(InputConstants.KEY_H);
        if (mining) {
            command("chargeinfo toggle");
        } else {
            key(InputConstants.KEY_N);
        }
        clearChat();
    }

    private void charges(int count) {
        server("item replace entity @a hotbar.0 with blaze_rod[custom_name={text:\"Crystal Antler\",color:\"aqua\","
                + "italic:false},lore=[\"Charges: " + count + " / 25\"]]");
    }

    private void contract(String slot, String kind, int blocks) {
        server("item replace entity @a " + slot + " with paper[custom_name={text:\"" + kind + " Mining Contract\","
                + "color:\"gold\",italic:false},lore=[\"20,600 XP\",\"\",\"BLOCKS " + blocks * 100 / 2850
                + "%\",\"■■■■□□□□□□\",\"" + String.format("%,d", blocks) + " 2,850\",\"MINES: \uA8F2 \uA8F3 \uA8F4\"]]");
    }

    private void map(String slot, int blocks) {
        server("item replace entity @a " + slot + " with filled_map[custom_name={text:\"Luxury Treasure Map\","
                + "color:\"light_purple\",italic:false},lore=[\"BLOCKS " + blocks * 100 / 5000
                + "%\",\"■□□□□□□□□□\",\"" + blocks + " 5,000\"]]");
    }

    private void bar(String prestige, String rank, String popup) {
        server("bossbar set test:hud name \"1\uF015\uEFCC\uE004" + prestige + "\uF002-\uF002" + rank + "\uF06E2.01K"
                + STATS + popup + "\"");
        world.getConnection().waitForClientboundPackets();
        context.waitTicks(2);
    }

    /** A popup with its own icon, as a different block gives. */
    private void popup(String prestige, String rank, int xp) {
        String icon = popups++ % 2 == 0 ? "\uDB81\uDF96" : "\uDB81\uDF46";
        bar(prestige, rank, "\uF044" + icon + "+" + xp + "\u200AXP");
    }

    private static String card(String name) {
        return ProgressPeek.cards().stream().filter(card -> card.toUpperCase(java.util.Locale.ROOT).contains(name))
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

    private void command(String command) {
        context.runOnClient(client -> client.player.connection.sendCommand(command));
        context.waitTicks(2);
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
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The mods time things with the real clock, which test ticks do not follow. */
    private void sleep(long millis) {
        until(null, millis, () -> false);
    }

    private void until(String what, long millis, BooleanSupplier done) {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            if (done.getAsBoolean()) {
                check(what, true);
                return;
            }
            context.waitTick();
        }
        if (what != null) {
            check(what, done.getAsBoolean());
        }
    }

    private void part(String name, Runnable test) {
        try {
            test.run();
        } catch (Throwable e) {
            LOG.error("[test] {} STOPPED", name, e);
            failures.add(name + " stopped: " + e);
            context.runOnClient(client -> client.gui.setScreen(null));
        }
    }

    private void check(String what, boolean ok) {
        LOG.info("[test] {} {}", ok ? "OK    " : "FAILED", what);
        if (!ok) {
            failures.add(what);
        }
    }
}
