package dev.progresshud;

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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.Set;

public final class ItemScanner {
    /** Slots 0-8 are the hotbar, 9-35 the main inventory. */
    private static final int MAIN_SLOTS = 36;
    private static final String CONTRACT = "MINING CONTRACT";
    private static final String MAP = "TREASURE MAP";

    private ItemScanner() {
    }

    private record Found(ActiveTracker.Entry entry, List<Component> lines) {
    }

    public static List<ProgressCard> scan(Player player, ActiveTracker tracker, RateMeter meter) {
        Inventory inventory = player.getInventory();
        List<Found> found = new ArrayList<>();

        // One extra pass (i == MAIN_SLOTS) covers the offhand.
        for (int i = 0; i <= MAIN_SLOTS; i++) {
            ItemStack stack = i < MAIN_SLOTS ? inventory.getItem(i) : player.getOffhandItem();
            if (stack.isEmpty()) {
                continue;
            }
            String name = ProgressLines.normalize(plain(stack.getHoverName()));
            String kind = name.contains(CONTRACT) ? CONTRACT : name.contains(MAP) ? MAP : null;
            if (kind != null) {
                Found item = extract(i, kind, name, stack);
                if (item != null) {
                    found.add(item);
                }
            }
        }

        Set<Integer> active = tracker.update(found.stream().map(Found::entry).toList());

        Component rate = mapRate(found, active, meter);

        // Contracts first, then maps; the sort is stable, so slot order is kept within each.
        return found.stream()
                .sorted(Comparator.comparing((Found f) -> !f.entry().kind().equals(CONTRACT)))
                .map(f -> {
                    boolean isActive = active.contains(f.entry().slot());
                    return card(f, isActive, isActive && f.entry().kind().equals(MAP) ? rate : null);
                })
                .toList();
    }

    /** The Blocks/Min line for the active treasure map, or null if no map is active. */
    private static Component mapRate(List<Found> found, Set<Integer> active, RateMeter meter) {
        for (Found f : found) {
            ActiveTracker.Entry entry = f.entry();
            if (entry.kind().equals(MAP) && active.contains(entry.slot())) {
                OptionalLong rate = meter.update(entry.signature(), entry.current(), System.nanoTime() / 1_000_000);
                String value = rate.isPresent() ? String.format(Locale.US, "%,d", rate.getAsLong()) : "--";
                return Component.literal("Blocks/Min: ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(value).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
            }
        }
        meter.reset();
        return null;
    }

    /** Returns null if the item has no progress block. */
    private static Found extract(int slot, String kind, String name, ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            return null;
        }
        // styledLines() applies the same default lore style the vanilla tooltip does.
        List<Component> lines = lore.styledLines();
        List<String> text = lines.stream().map(ItemScanner::plain).toList();
        int start = ProgressLines.find(text);
        int length = 3;
        if (start < 0) {
            // Some items put everything on one line: "26/2,700 BLOCKS".
            start = ProgressLines.findCompact(text);
            length = 1;
        }
        if (start < 0) {
            return null;
        }
        List<Component> card = new ArrayList<>(5);
        card.add(readableTitle(stack.getHoverName()));
        card.addAll(lines.subList(start, start + length));
        int mines = ProgressLines.findMines(text);
        if (mines >= 0) {
            card.add(readableMines(lines.get(mines), text.get(mines)));
        }

        // The count is the last line of the three, or the only line.
        long[] counts = ActiveTracker.counts(text.get(start + length - 1));
        String objective = ProgressLines.normalize(text.get(start)).replaceAll("[^A-Z]", "");
        String signature = name + "|" + objective + "|" + counts[1];
        return new Found(new ActiveTracker.Entry(slot, kind, signature, counts[0], counts[1]), card);
    }

    /**
     * Redraws the title in the default font, keeping its colors. The server's title uses
     * resource pack fonts and spacing characters that do not show up outside its tooltip.
     */
    private static Component readableTitle(Component title) {
        MutableComponent result = Component.empty();
        appendReadable(result, title, null);
        return result;
    }

    /** Walks a text and its children; a child without a color takes its parent's. */
    private static void appendReadable(MutableComponent result, Component node, TextColor inherited) {
        TextColor own = node.getStyle().getColor();
        TextColor color = own != null ? own : inherited;

        // getString() is this node's own text followed by all of its children's.
        String full = node.getString();
        int childLength = 0;
        for (Component child : node.getSiblings()) {
            childLength += child.getString().length();
        }
        String segment = full.substring(0, full.length() - childLength);

        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (c == '\u00a7' && i + 1 < segment.length()) {
                kept.append(c).append(segment.charAt(++i));
            } else if ((c >= ' ' && c <= '~') || c == '\u2019' || (Character.isLetter(c) && (c < 0x2C00 || (c >= 0xA720 && c <= 0xA7FF)))
                    // Small-capital F and S live in a higher block than the other small capitals.
                    || (c >= 0xA720 && c <= 0xA7FF)) {
                kept.append(c);
            }
        }
        if (!kept.isEmpty()) {
            Style plainStyle = Style.EMPTY.withBold(true);
            result.append(Component.literal(kept.toString())
                    .setStyle(color == null ? plainStyle : plainStyle.withColor(color)));
        }

        for (Component child : node.getSiblings()) {
            appendReadable(result, child, color);
        }
    }

    /** Swaps the small mine icons for large plain letters where the letters can be read. */
    private static Component readableMines(Component original, String text) {
        String letters = ProgressLines.mineLetters(text);
        if (letters.isEmpty()) {
            return original;
        }
        return Component.literal("MINES: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(letters).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
    }

    private static ProgressCard card(Found found, boolean active, Component rate) {
        List<Component> lines = new ArrayList<>(found.lines());
        if (active) {
            lines.set(0, Component.empty()
                    .append(lines.getFirst())
                    .append(Component.literal("  Active").withStyle(style -> style
                            .withColor(ChatFormatting.GREEN)
                            .withBold(true)
                            .withItalic(false))));
        }
        if (rate != null) {
            lines.add(rate);
        }
        return new ProgressCard(List.copyOf(lines), found.entry().kind().equals(MAP));
    }

    private static String plain(Component component) {
        return ChatFormatting.stripFormatting(component.getString());
    }
}
