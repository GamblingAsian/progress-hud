package dev.progresshud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class HudRenderer {
    private static final int PADDING = 4;
    private static final int GAP = 3;
    private static final int BACKGROUND = 0x90000000;
    private static final int TEXT = 0xFFFFFFFF;

    private HudRenderer() {
    }

    /** Size of the whole stack in unscaled pixels. */
    public record Size(int width, int height) {
    }

    public static Size measure(Font font, List<ProgressCard> cards) {
        int width = 0;
        int height = 0;
        for (ProgressCard card : cards) {
            width = Math.max(width, cardWidth(font, card));
            height += cardHeight(font, card) + GAP;
        }
        return new Size(width, Math.max(0, height - GAP));
    }

    public static void draw(GuiGraphicsExtractor graphics, Font font, List<ProgressCard> cards, HudConfig config) {
        Size size = measure(font, cards);
        // Clamp at draw time only, so a smaller window does not overwrite the saved position.
        int x = Math.clamp(config.x, 0, Math.max(0, graphics.guiWidth() - (int) (size.width() * config.scale)));
        int y = Math.clamp(config.y, 0, Math.max(0, graphics.guiHeight() - (int) (size.height() * config.scale)));

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(config.scale, config.scale);

        int top = 0;
        for (ProgressCard card : cards) {
            int height = cardHeight(font, card);
            graphics.fill(0, top, cardWidth(font, card), top + height, BACKGROUND);
            int lineY = top + PADDING;
            for (Component line : card.lines()) {
                graphics.text(font, line, PADDING, lineY, TEXT, true);
                lineY += font.lineHeight + 1;
            }
            top += height + GAP;
        }

        graphics.pose().popMatrix();
    }

    private static int cardWidth(Font font, ProgressCard card) {
        int widest = 0;
        for (Component line : card.lines()) {
            widest = Math.max(widest, font.width(line));
        }
        return widest + PADDING * 2;
    }

    private static int cardHeight(Font font, ProgressCard card) {
        return card.lines().size() * (font.lineHeight + 1) - 1 + PADDING * 2;
    }
}
