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
import java.util.Locale;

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
            String name = plain(stack.getHoverName()).toUpperCase(Locale.ROOT);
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
        int start = ProgressLines.find(lines.stream().map(ItemScanner::plain).toList());
        if (start < 0) {
            return null;
        }
        return new ProgressCard(List.of(
                stack.getHoverName(),
                lines.get(start),
                lines.get(start + 1),
                lines.get(start + 2)));
    }

    private static String plain(Component component) {
        return ChatFormatting.stripFormatting(component.getString());
    }
}
