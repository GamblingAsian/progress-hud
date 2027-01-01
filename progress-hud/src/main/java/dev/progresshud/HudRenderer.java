package dev.progresshud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class HudRenderer {
    private static final int PADDING = 4;
    private static final int GAP = 3;
    private static final int COLUMN_GAP = 8;
    private static final int TEXT = 0xFFFFFFFF;

    private HudRenderer() {
    }

    /** Where one card goes, its size, and where its ETA starts, in unscaled pixels. */
    private record Box(int left, int top, int width, int height, int etaLeft) {
    }

    /** Every card's box, and the size of the whole block, in unscaled pixels. */
    private record Layout(List<Box> boxes, int width, int height) {
    }

    // Measuring text is the slow part of drawing, and cards only change when the inventory is scanned.
    private static List<ProgressCard> lastCards;
    private static int lastMaxHeight;
    private static Layout lastLayout;

    /** The {width, height} of what was drawn last, in unscaled pixels. */
    static int[] lastSize() {
        return lastLayout == null ? new int[]{0, 0} : new int[]{lastLayout.width(), lastLayout.height()};
    }

    private static Layout cachedLayout(Font font, List<ProgressCard> cards, int maxHeight) {
        if (cards != lastCards || maxHeight != lastMaxHeight) {
            lastLayout = layout(font, cards, maxHeight);
            lastCards = cards;
            lastMaxHeight = maxHeight;
        }
        return lastLayout;
    }

    /** Contracts go in the left column and maps to their right. A column that is too tall wraps. */
    private static Layout layout(Font font, List<ProgressCard> cards, int maxHeight) {
        List<Box> boxes = new ArrayList<>(cards.size());
        int left = 0;
        int top = 0;
        int columnWidth = 0;
        int height = 0;
        boolean columnHasMaps = false;
        for (ProgressCard card : cards) {
            int cardHeight = cardHeight(font, card);
            if (top > 0 && (card.treasureMap() != columnHasMaps || top + cardHeight > maxHeight)) {
                left += columnWidth + COLUMN_GAP;
                top = 0;
                columnWidth = 0;
            }
            columnHasMaps = card.treasureMap();
            int cardWidth = cardWidth(font, card);
            int etaLeft = card.eta() == null ? 0 : left + PADDING + etaRight(font, card) - font.width(card.eta());
            boxes.add(new Box(left, top, cardWidth, cardHeight, etaLeft));
            columnWidth = Math.max(columnWidth, cardWidth);
            height = Math.max(height, top + cardHeight);
            top += cardHeight + GAP;
        }
        return new Layout(boxes, left + columnWidth, height);
    }

    /** Draws the cards and returns the {x, y} they were drawn at, which is always on screen. */
    public static int[] draw(GuiGraphicsExtractor graphics, Font font, List<ProgressCard> cards, HudConfig config) {
        Layout layout = cachedLayout(font, cards, (int) (graphics.guiHeight() / config.scale));
        // Clamp at draw time only, so a smaller window does not overwrite the saved position.
        int x = Math.clamp(config.x, 0, Math.max(0, graphics.guiWidth() - (int) (layout.width() * config.scale)));
        int y = Math.clamp(config.y, 0, Math.max(0, graphics.guiHeight() - (int) (layout.height() * config.scale)));

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(config.scale, config.scale);

        // Black with the configured alpha.
        int background = (int) (Math.clamp(config.backgroundOpacity, 0f, 1f) * 255) << 24;

        for (int i = 0; i < cards.size(); i++) {
            ProgressCard card = cards.get(i);
            Box box = layout.boxes().get(i);
            if (background != 0) {
                graphics.fill(box.left(), box.top(), box.left() + box.width(), box.top() + box.height(), background);
            }
            int lineY = box.top() + PADDING;
            for (Component line : card.lines()) {
                graphics.text(font, line, box.left() + PADDING, lineY, TEXT, true);
                lineY += font.lineHeight + 1;
            }
            if (card.eta() != null) {
                graphics.text(font, card.eta(), box.etaLeft(), lineY - font.lineHeight - 1, TEXT, true);
            }
        }

        graphics.pose().popMatrix();
        return new int[]{x, y};
    }

    /** Big centred messages in the upper part of the screen, one under another. */
    public static void drawAlerts(GuiGraphicsExtractor graphics, Font font, List<Component> messages) {
        int y = graphics.guiHeight() / 4;
        for (Component message : messages) {
            // Double size, shrunk if a long name would run off the screen.
            float scale = Math.min(2.0f, (graphics.guiWidth() - 10) / (float) Math.max(1, font.width(message)));
            graphics.pose().pushMatrix();
            graphics.pose().translate(graphics.guiWidth() / 2f, y);
            graphics.pose().scale(scale, scale);
            graphics.centeredText(font, message, 0, 0, TEXT);
            graphics.pose().popMatrix();
            y += (int) ((font.lineHeight + 3) * scale);
        }
    }

    private static int cardWidth(Font font, ProgressCard card) {
        int widest = 0;
        for (Component line : card.lines()) {
            widest = Math.max(widest, font.width(line));
        }
        if (card.eta() != null) {
            widest = Math.max(widest, etaRight(font, card));
        }
        return widest + PADDING * 2;
    }

    /** Where the ETA ends: level with the progress block, or further out if it would hit Blocks/Min. */
    private static int etaRight(Font font, ProgressCard card) {
        int beside = font.width(card.lines().getLast()) + COLUMN_GAP + font.width(card.eta());
        return Math.max(font.width(card.lines().get(card.progressLine())), beside);
    }

    private static int cardHeight(Font font, ProgressCard card) {
        return card.lines().size() * (font.lineHeight + 1) - 1 + PADDING * 2;
    }
}
