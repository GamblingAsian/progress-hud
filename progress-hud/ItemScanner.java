package dev.progresshud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Consumer;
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

    public static List<ProgressCard> scan(Player player, ActiveTracker tracker, RateMeter contractMeter, RateMeter mapMeter,
            CompletionWatcher watcher, Consumer<Component> onMapCompleted) {
        Inventory inventory = player.getInventory();
        ArrayList<Found> found = new ArrayList<Found>();
        ArrayList<CompletionWatcher.Seen> maps = new ArrayList<CompletionWatcher.Seen>();
        Map<String, Component> mapTitles = new HashMap<String, Component>();
        for (int i = 0; i <= MAIN_SLOTS; ++i) {
            ItemStack stack = i < MAIN_SLOTS ? inventory.getItem(i) : player.getOffhandItem();
            if (stack.isEmpty()) continue;
            String name = ProgressLines.normalize(ItemScanner.plain(stack.getHoverName()));
            String kind = name.contains(CONTRACT) ? CONTRACT : (name.contains(MAP) ? MAP : null);
            if (kind == null) continue;
            Found item = ItemScanner.extract(i, kind, name, stack);
            if (kind.equals(MAP) && (item != null || ItemScanner.saysComplete(stack))) {
                maps.add(new CompletionWatcher.Seen(name, item == null || ItemScanner.finished(item)));
                mapTitles.put(name, ItemScanner.readableTitle(stack.getHoverName()));
            }
            if (item == null) continue;
            found.add(item);
        }
        for (String completed : watcher.update(maps)) {
            onMapCompleted.accept(mapTitles.get(completed));
        }
        Set<Integer> active = tracker.update(found.stream().map(Found::entry).toList());
        Component contractRate = ItemScanner.rate(found, active, CONTRACT, contractMeter);
        Component mapRate = ItemScanner.rate(found, active, MAP, mapMeter);
        return found.stream().sorted(Comparator.comparing((Found f) -> !f.entry().kind().equals(CONTRACT))).map(f -> {
            boolean isActive = active.contains(f.entry().slot());
            Component rate = f.entry().kind().equals(CONTRACT) ? contractRate : mapRate;
            return ItemScanner.card(f, isActive, isActive ? rate : null);
        }).toList();
    }

    private static boolean finished(Found item) {
        return item.entry().finished() || ProgressLines.isComplete(ItemScanner.plain(item.lines().get(1)));
    }

    /** For a finished map whose progress lines have been replaced by a "completed" message. */
    private static boolean saysComplete(ItemStack stack) {
        ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
        return lore != null && lore.styledLines().stream()
                .anyMatch(line -> ProgressLines.normalize(ItemScanner.plain(line)).contains("COMPLETED"));
    }

    private static Component rate(List<Found> found, Set<Integer> active, String kind, RateMeter meter) {
        for (Found f : found) {
            ActiveTracker.Entry entry = f.entry();
            if (!entry.kind().equals(kind) || !active.contains(entry.slot())) continue;
            OptionalLong rate = meter.update(entry.signature(), entry.current(), System.nanoTime() / 1000000L);
            String value = rate.isPresent() ? String.format(Locale.US, "%,d", rate.getAsLong()) : "--";
            return Component.literal((String)"Blocks/Min: ").withStyle(ChatFormatting.GRAY).append((Component)Component.literal((String)value).withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD}));
        }
        meter.reset();
        return null;
    }

    private static Found extract(int slot, String kind, String name, ItemStack stack) {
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
        ArrayList<Component> card = new ArrayList<Component>(5);
        card.add(ItemScanner.readableTitle(stack.getHoverName()));
        card.addAll(lines.subList(start, start + length));
        int mines = ProgressLines.findMines(text);
        if (mines >= 0) {
            card.add(ItemScanner.readableMines((Component)lines.get(mines), text.get(mines)));
        }
        if (kind.equals(CONTRACT)) {
            card.addAll(ItemScanner.rewards(lines, text, start));
        }
        long[] counts = ActiveTracker.counts(text.get(start + length - 1));
        String objective = ProgressLines.normalize(text.get(start)).replaceAll("[^A-Z]", "");
        String signature = name + "|" + objective + "|" + counts[1];
        return new Found(new ActiveTracker.Entry(slot, kind, signature, counts[0], counts[1]), card);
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
        String letters = ProgressLines.mineLetters(text);
        if (letters.isEmpty()) {
            return original;
        }
        return Component.literal((String)"MINES: ").withStyle(ChatFormatting.GRAY).append((Component)Component.literal((String)letters).withStyle(new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.BOLD}));
    }

    private static ProgressCard card(Found found, boolean active, Component rate) {
        ArrayList<Component> lines = new ArrayList<Component>(found.lines());
        if (active) {
            lines.set(0, (Component)Component.empty().append((Component)lines.getFirst()).append((Component)Component.literal((String)"  Active").withStyle(style -> style.withColor(ChatFormatting.GREEN).withBold(Boolean.valueOf(true)).withItalic(Boolean.valueOf(false)))));
        }
        if (rate != null) {
            lines.add(rate);
        }
        return new ProgressCard(List.copyOf(lines), found.entry().kind().equals(MAP));
    }

    private static String plain(Component component) {
        return ChatFormatting.stripFormatting((String)component.getString());
    }

    private record Found(ActiveTracker.Entry entry, List<Component> lines) {
    }
}

