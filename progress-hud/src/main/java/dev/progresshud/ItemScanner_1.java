package dev.progresshud;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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

    public static List<ProgressCard> scan(Player player, ActiveTracker tracker) {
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

        // Contracts first, then maps; the sort is stable, so slot order is kept within each.
        return found.stream()
                .sorted(Comparator.comparing((Found f) -> !f.entry().kind().equals(CONTRACT)))
                .map(f -> card(f, active.contains(f.entry().slot())))
                .toList();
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
        if (start < 0) {
            return null;
        }
        List<Component> card = new ArrayList<>(5);
        card.add(stack.getHoverName());
        card.addAll(lines.subList(start, start + 3));
        int mines = ProgressLines.findMines(text);
        if (mines >= 0) {
            card.add(lines.get(mines));
        }

        long[] counts = ActiveTracker.counts(text.get(start + 2));
        String objective = text.get(start).replaceAll("[0-9.,%]", "").strip();
        String signature = name + "|" + objective + "|" + counts[1];
        return new Found(new ActiveTracker.Entry(slot, kind, signature, counts[0], counts[1]), card);
    }

    private static ProgressCard card(Found found, boolean active) {
        List<Component> lines = new ArrayList<>(found.lines());
        if (active) {
            lines.set(0, Component.empty()
                    .append(lines.getFirst())
                    .append(Component.literal("  Active").withStyle(style -> style
                            .withColor(ChatFormatting.GREEN)
                            .withBold(true)
                            .withItalic(false))));
        }
        return new ProgressCard(List.copyOf(lines));
    }

    private static String plain(Component component) {
        return ChatFormatting.stripFormatting(component.getString());
    }
}
