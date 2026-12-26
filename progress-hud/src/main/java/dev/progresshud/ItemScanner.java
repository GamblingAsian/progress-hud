package dev.progresshud;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

public final class ItemScanner {
    /** Slots 0-8 are the hotbar, 9-35 the main inventory. */
    private static final int MAIN_SLOTS = 36;

    private ItemScanner() {
    }

    public static List<ProgressCard> scan(Player player) {
        Inventory inventory = player.getInventory();
        ProgressCard contract = null;
        ProgressCard map = null;

        // One extra pass (i == MAIN_SLOTS) covers the offhand.
        for (int i = 0; i <= MAIN_SLOTS && (contract == null || map == null); i++) {
            ItemStack stack = i < MAIN_SLOTS ? inventory.getItem(i) : player.getOffhandItem();
            if (stack.isEmpty()) {
                continue;
            }
            String name = ProgressLines.normalize(plain(stack.getHoverName()));
            if (contract == null && name.contains("MINING CONTRACT")) {
                contract = extract(stack);
            } else if (map == null && name.contains("TREASURE MAP")) {
                map = extract(stack);
            }
        }

        List<ProgressCard> cards = new ArrayList<>(2);
        if (contract != null) {
            cards.add(contract);
        }
        if (map != null) {
            cards.add(map);
        }
        return List.copyOf(cards);
    }

    /** Returns null if the item has no progress block, so a later matching item can be used. */
    private static ProgressCard extract(ItemStack stack) {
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
        return new ProgressCard(List.copyOf(card));
    }

    private static String plain(Component component) {
        return ChatFormatting.stripFormatting(component.getString());
    }
}
