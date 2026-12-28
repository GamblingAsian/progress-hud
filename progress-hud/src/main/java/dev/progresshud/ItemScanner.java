package dev.progresshud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class ItemScanner {
    private static final int MAIN_SLOTS = 36;
    private static final String CONTRACT = "MINING CONTRACT";
    private static final String MAP = "TREASURE MAP";

    private static final Pattern REWARD = Pattern.compile("^[^A-Z0-9+]*[0-9][0-9,.]*[KMB]?\\b[^0-9%+]*\\b(XP|GEMS?|SHARDS?)\\b");

    private ItemScanner() {
    }

    public static List<ProgressCard> scan(Player player, ActiveTracker tracker, RateMeter contractMeter, RateMeter mapMeter, HudConfig config) {
        Inventory inventory = player.getInventory();
        ArrayList<Found> found = new ArrayList<Found>();
        int contractClaims = 0;
        int mapClaims = 0;
        for (int i = 0; i <= MAIN_SLOTS; ++i) {
            ItemStack stack = i < MAIN_SLOTS ? inventory.getItem(i) : player.getOffhandItem();
            if (stack.isEmpty()) continue;
            String name = ProgressLines.normalize(ItemScanner.plain(stack.getHoverName()));
            String kind = name.contains(CONTRACT) ? CONTRACT : (name.contains(MAP) ? MAP : null);
            if (kind == null) continue;
            Found item = ItemScanner.extract(i, kind, name, stack, config);
            // A finished item can lose its progress lines, so it may have no card of its own.
            if (item == null ? ItemScanner.saysClaim(stack) : item.entry().finished()) {
                if (kind.equals(CONTRACT)) {
                    contractClaims += stack.getCount();
                } else {
                    mapClaims += stack.getCount();
                }
            }
            if (item == null) continue;
            found.add(item);
        }
        Set<Integer> active = tracker.update(found.stream().map(Found::entry).toList());
        Rate contractRate = ItemScanner.rate(found, active, CONTRACT, contractMeter);
        Rate mapRate = ItemScanner.rate(found, active, MAP, mapMeter);
        ArrayList<ProgressCard> contracts = new ArrayList<ProgressCard>();
        ArrayList<ProgressCard> maps = new ArrayList<ProgressCard>();
        for (Found f : found) {
            boolean isActive = active.contains(f.entry().slot());
            Rate rate = f.entry().kind().equals(CONTRACT) ? contractRate : mapRate;
            ProgressCard card = ItemScanner.card(f, isActive, isActive && config.showRate ? rate : null);
            (card.treasureMap() ? maps : contracts).add(card);
        }
        if (config.showClaims && contractClaims > 0) {
            contracts.add(ItemScanner.claims(contractClaims, "contract", false));
        }
        if (config.showClaims && mapClaims > 0) {
            maps.add(ItemScanner.claims(mapClaims, "map", true));
        }
        contracts.addAll(maps);
        return contracts;
    }

    private static boolean saysClaim(ItemStack stack) {
        ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
        return lore != null && ProgressLines.saysClaim(lore.styledLines().stream().map(ItemScanner::plain).toList());
    }

    private static ProgressCard claims(int count, String thing, boolean treasureMap) {
        Component line = Component.literal(ProgressLines.claimLine(count, thing)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        return new ProgressCard(List.of(line), treasureMap, null, 0);
    }

    private static Rate rate(List<Found> found, Set<Integer> active, String kind, RateMeter meter) {
        for (Found f : found) {
            ActiveTracker.Entry entry = f.entry();
            if (!entry.kind().equals(kind) || !active.contains(entry.slot())) continue;
            OptionalLong rate = meter.update(entry.signature(), entry.current(), System.nanoTime() / 1000000L);
            String value = rate.isPresent() ? String.format(Locale.US, "%,d", rate.getAsLong()) : "--";
            String left = rate.isPresent() ? RateMeter.eta(entry.target() - entry.current(), rate.getAsLong()) : "--";
            return new Rate(ItemScanner.labelled("Blocks/Min: ", value), ItemScanner.labelled("ETA: ", left));
        }
        meter.reset();
        return null;
    }

    private static Component labelled(String label, String value) {
        return Component.literal((String)label).withStyle(ChatFormatting.GRAY).append((Component)Component.literal((String)value).withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD}));
    }

    private static Found extract(int slot, String kind, String name, ItemStack stack, HudConfig config) {
        ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
        if (lore == null) {
            return null;
        }
        List<Component> lines = lore.styledLines();
        List<String> text = lines.stream().map(ItemScanner::plain).toList();
        int start = ProgressLines.find(text);
        int length = 3;
        if (start < 0) {
            start = ProgressLines.findCompact(text);
            length = 1;
        }
        if (start < 0) {
            return null;
        }
        ArrayList<Component> card = new ArrayList<Component>(6);
        card.add(ItemScanner.readableTitle(stack.getHoverName()));
        // One-line contracts have no percentage, so add one where the other contracts show theirs.
        String percent = length == 1 && kind.equals(CONTRACT) ? ProgressLines.percentLine(text.get(start)) : null;
        if (percent != null) {
            card.add(Component.literal(percent).withStyle(ChatFormatting.WHITE));
        }
        card.addAll(lines.subList(start, start + length));
        int mines = ProgressLines.findMines(text);
        if (mines >= 0 && config.showMines) {
            card.add(ItemScanner.readableMines((Component)lines.get(mines), text.get(mines)));
        }
        if (kind.equals(CONTRACT) && config.showRewards) {
            card.addAll(ItemScanner.rewards(lines, text, start));
        }
        int progressLine = (percent != null ? 1 : 0) + length;
        long[] counts = ActiveTracker.counts(text.get(start + length - 1));
        String objective = ProgressLines.normalize(text.get(start)).replaceAll("[^A-Z]", "");
        String signature = name + "|" + objective + "|" + counts[1];
        return new Found(new ActiveTracker.Entry(slot, kind, signature, counts[0], counts[1]), card, progressLine);
    }

    /** XP, gem and shard amounts listed above the progress block. Bonus lines start with + and are left out. */
    private static List<Component> rewards(List<Component> lines, List<String> text, int progress) {
        ArrayList<Component> rewards = new ArrayList<Component>(3);
        for (int i = 0; i < progress; ++i) {
            if (REWARD.matcher(ProgressLines.normalize(text.get(i))).find()) {
                rewards.add(lines.get(i));
            }
        }
        return rewards;
    }

    private static Component readableTitle(Component title) {
        MutableComponent result = Component.empty();
        ItemScanner.appendReadable(result, title, null);
        return result;
    }

    private static void appendReadable(MutableComponent result, Component node, TextColor inherited) {
        TextColor own = node.getStyle().getColor();
        TextColor color = own != null ? own : inherited;
        String full = node.getString();
        int childLength = 0;
        for (Component child : node.getSiblings()) {
            childLength += child.getString().length();
        }
        String segment = full.substring(0, full.length() - childLength);
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < segment.length(); ++i) {
            char c = segment.charAt(i);
            if (c == '\u00a7' && i + 1 < segment.length()) {
                kept.append(c).append(segment.charAt(++i));
                continue;
            }
            if (!(c >= ' ' && c <= '~' || c == '\u2019' || Character.isLetter(c) && (c < '\u2c00' || c >= '\ua720' && c <= '\ua7ff')) && (c < '\ua720' || c > '\ua7ff')) continue;
            kept.append(c);
        }
        if (!kept.isEmpty()) {
            Style plainStyle = Style.EMPTY.withBold(Boolean.valueOf(true));
            result.append((Component)Component.literal((String)kept.toString()).setStyle(color == null ? plainStyle : plainStyle.withColor(color)));
        }
        for (Component child : node.getSiblings()) {
            ItemScanner.appendReadable(result, child, color);
        }
    }

    private static Component readableMines(Component original, String text) {
        String letters = ProgressLines.mineLetters(text, MineIcons.letters());
        // Without known icons, show the server's own rather than guess a letter.
        if (letters.isEmpty()) {
            return original;
        }
        return Component.literal((String)"MINES: ").withStyle(ChatFormatting.GRAY).append((Component)Component.literal((String)letters).withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD}));
    }

    private static ProgressCard card(Found found, boolean active, Rate rate) {
        ArrayList<Component> lines = new ArrayList<Component>(found.lines());
        if (active) {
            lines.set(0, (Component)Component.empty().append((Component)lines.getFirst()).append((Component)Component.literal((String)"  Active").withStyle(style -> style.withColor(ChatFormatting.GREEN).withBold(Boolean.valueOf(true)).withItalic(Boolean.valueOf(false)))));
        }
        if (rate != null) {
            lines.add(rate.line());
        }
        return new ProgressCard(List.copyOf(lines), found.entry().kind().equals(MAP),
                rate == null ? null : rate.eta(), found.progressLine());
    }

    private static String plain(Component component) {
        return ChatFormatting.stripFormatting((String)component.getString());
    }

    private record Found(ActiveTracker.Entry entry, List<Component> lines, int progressLine) {
    }

    private record Rate(Component line, Component eta) {
    }
}

