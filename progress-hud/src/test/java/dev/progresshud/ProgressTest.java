package dev.progresshud;

import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs before every release, because a release is installed by everyone's updater. */
class ProgressTest {
    @Test
    void completedNotices() {
        assertEquals("Scholar's Mining Contract", ProgressLines.completedName(
                "! Your \uE123 Scholar's Mining Contract is complete. Right-click it to claim 20,600 XP."));
        assertEquals("Standard Treasure Map", ProgressLines.completedName(
                "Your Standard Treasure map is ready. Right-Click it to claim."));
        assertNull(ProgressLines.completedName("[VIP] Bob: your scholar's mining contract is complete"));
        assertNull(ProgressLines.completedName("Only your first contract gets progress."));
    }

    @Test
    void percentOfOneLineContracts() {
        assertEquals("BLOCKS 0.9%", ProgressLines.percentLine("27/2,850 \u0299\u029f\u1d0f\u1d04\u1d0b\ua731"));
        assertEquals("BLOCKS 99.9%", ProgressLines.percentLine("2,849/2,850 BLOCKS"));
        assertEquals("BLOCKS 100%", ProgressLines.percentLine("2,850/2,850 BLOCKS"));
        assertNull(ProgressLines.percentLine("Bag (3/3)"));
    }

    @Test
    void findsProgressInLore() {
        assertEquals(1, ProgressLines.find(List.of("+50% QUILL BONUS", "BLOCKS 36%", "||||", "1,030 2,850")));
        assertEquals(1, ProgressLines.findCompact(List.of("Card Pack (1/4)", "27/2,850 BLOCKS")));
    }

    /** MineBounds' pack of 2026-12-28 moved every icon up by one, from A8F2 to A8F3. */
    @Test
    void mineIconsFollowThePack() {
        for (char first : new char[]{'\uA8F2', '\uA8F3'}) {
            var icons = MineIcons.read(new StringReader("{\"providers\":[{\"type\":\"reference\",\"id\":\"nexo:shift\"},"
                    + sheet("minebounds:ranks/member.png", (char) (first - 6), 1) + ","
                    + sheet("minebounds:ranks/prison_ranks.png", (char) (first - 0x131), 13) + ","
                    + sheet("minebounds:ranks/prison_ranks.png", first, 13) + "]}"));
            assertEquals(52, icons.size());
            for (char sheet : new char[]{first, (char) (first - 0x131)}) {
                StringBuilder line = new StringBuilder("\u1d0d\u026a\u0274\u1d07\ua731: ");
                for (char mine : "ABGM".toCharArray()) {
                    line.append((char) (sheet + mine - 'A')).append('\uF002');
                }
                assertEquals("A B G M", ProgressLines.mineLetters(line.toString(), icons));
            }
        }
        assertEquals("A B", ProgressLines.mineLetters("MINES: A, B", Map.of()));
        assertEquals("", ProgressLines.mineLetters("MINES: \uA8F2", Map.of()));
    }

    /** A picture font entry with two rows, or one if the rows are a single character. */
    private static String sheet(String file, char first, int width) {
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < (width == 1 ? 1 : 26); i++) {
            rows.append(i > 0 && i % width == 0 ? "\",\"" : "").append((char) (first + i));
        }
        return "{\"type\":\"bitmap\",\"file\":\"" + file + "\",\"ascent\":7,\"height\":7,\"chars\":[\"" + rows + "\"]}";
    }

    @Test
    void readyToClaim() {
        assertTrue(ProgressLines.saysClaim(List.of("Card Pack (1/4)", "\u2192 \u0280\u026a\u0262\u029c\u1d1b-\u1d04\u029f\u026a\u1d04\u1d0b \u1d1b\u1d0f \u1d04\u029f\u1d00\u026a\u1d0d")));
        assertFalse(ProgressLines.saysClaim(List.of("unlock this treasure map and claim your rewards!", "RIGHT CLICK FOR PROGRESS")));
        assertEquals("1 map ready to claim", ProgressLines.claimLine(1, "map"));
        assertEquals("2 maps ready to claim", ProgressLines.claimLine(2, "map"));
    }

    @Test
    void rateAndEta() {
        RateMeter meter = new RateMeter();
        meter.update("a", 0, 0);
        meter.update("a", 10, 1_000);
        assertEquals(60, meter.update("a", 20, 11_000).orElseThrow());
        assertEquals(0, meter.update("a", 20, 50_000).orElseThrow());
        assertEquals("15m 10s", RateMeter.eta(1820, 120));
        assertEquals("1h 16m", RateMeter.eta(4574, 60));
        assertEquals("--", RateMeter.eta(100, 0));
    }

    @Test
    void activeFollowsProgress() {
        ActiveTracker tracker = new ActiveTracker();
        assertEquals(Set.of(1), tracker.update(List.of(entry(1, "a", 5), entry(2, "b", 5))));
        assertEquals(Set.of(2), tracker.update(List.of(entry(1, "a", 5), entry(2, "b", 6))));
        assertEquals(Set.of(1), tracker.update(List.of(entry(1, "a", 5), entry(2, "b", 100))));
    }

    @Test
    void finderRanksMinesByShare() {
        BlockFinder finder = BlockFinder.load();
        assertEquals(42, finder.search("").size());
        // The only Common block of mine I. Everywhere else it shares that with a second one.
        List<BlockFinder.Result> blackstone = finder.minesWith(finder.search("blackstone").getFirst());
        assertEquals("I · Island of Isolation", blackstone.getFirst().mine());
        assertEquals("70%", blackstone.getFirst().percent());
        assertEquals("Rank I · Prestige 1+", blackstone.getFirst().access());
        assertEquals(2, blackstone.get(1).place());
        assertEquals(2, blackstone.getLast().place());
        assertEquals("35%", blackstone.getLast().percent());

        List<BlockFinder.Result> quartz = finder.minesWith(finder.search("quartz block").getFirst());
        assertEquals("Rare", quartz.getFirst().rarity());
        assertEquals("2.25%", quartz.getFirst().percent());
        assertEquals("0.5%", quartz.getLast().percent());

        for (BlockFinder.Block block : finder.search("")) {
            List<BlockFinder.Result> mines = finder.minesWith(block);
            assertFalse(mines.isEmpty(), block.name());
            for (int i = 1; i < mines.size(); i++) {
                assertTrue(mines.get(i - 1).share() >= mines.get(i).share(), block.name());
            }
        }
    }

    @Test
    void finderSearch() {
        BlockFinder finder = BlockFinder.load();
        assertEquals("Stone", finder.search("stone").getFirst().name());
        assertEquals("Block of Iron", finder.search(" Iron BLOCK ").getFirst().name());
        assertTrue(finder.search("dirt").isEmpty());
        assertTrue(finder.search("[(").isEmpty());
    }

    @Test
    void finderReadsElderMaps() {
        BlockFinder finder = BlockFinder.load();
        assertEquals("Mossy Cobblestone", finder.blockOnMap("Elder Treasure Map", List.of("ᴍᴏꜱꜱʏ ᴄᴏʙʙʟᴇꜱᴛᴏɴᴇ 12%", "||||", "10 7,750")));
        assertEquals("", finder.blockOnMap("Elder Treasure Map", List.of("Stone or Tuff")));
        assertEquals("", finder.blockOnMap("Elder Treasure Map", List.of("BLOCKS 12%")));
        assertEquals("", finder.blockOnMap("Deadlands Treasure Map", List.of("Deepslate Mace (1/3)")));
    }

    @Test
    void versions() {
        assertTrue(Updater.newer("1.0.10", "1.0.9"));
        assertFalse(Updater.newer("1.0.25", "1.0.25"));
        assertFalse(Updater.newer("1.0.9", "1.0.10"));
    }

    private static ActiveTracker.Entry entry(int slot, String name, long current) {
        return new ActiveTracker.Entry(slot, "MINING CONTRACT", name, current, 100);
    }
}
