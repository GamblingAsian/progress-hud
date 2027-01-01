package dev.progresshud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

public class HudEditScreen extends Screen {
    private static final List<ProgressCard> SAMPLE = List.of(new ProgressCard(List.of(
            Component.literal("MINING CONTRACT"),
            Component.literal("BLOCKS 82%"),
            Component.literal("■■■■■■■■□□"),
            Component.literal("2,804 3,400"),
            Component.literal("MINES: B C H"))));

    private final HudConfig config;
    /** Where the HUD was last drawn, which can differ from the saved position in a small window. */
    private int[] drawn;
    /** The exact position during a drag. Whole pixels alone would lose slow movements. */
    private double dragX;
    private double dragY;
    /** False while the mouse button was pressed on something else, such as the settings button. */
    private boolean moving;

    public HudEditScreen(HudConfig config) {
        super(Component.translatable("screen.progresshud.edit"));
        this.config = config;
        this.drawn = new int[]{config.x, config.y};
    }

    /** The player's cards, or an example when there are none. */
    static List<ProgressCard> cardsToShow() {
        return ProgressHudClient.cards().isEmpty() ? SAMPLE : ProgressHudClient.cards();
    }

    @Override
    protected void init() {
        this.addRenderableWidget(Button.builder(Component.translatable("screen.progresshud.settings"),
                button -> this.minecraft.gui.setScreen(new HudSettingsScreen(this, this.config)))
                .bounds(this.width / 2 - 75, this.height / 2 + 14, 150, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        this.drawn = HudRenderer.draw(graphics, this.font, cardsToShow(), this.config);
        graphics.centeredText(this.font, this.title, this.width / 2, this.height / 2, 0xFFFFFFFF);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // No blur or dimming, so the HUD can be placed against the real game view.
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        this.moving = true;
        // Returning true makes this screen receive the drag events that follow.
        this.setDragging(true);
        this.dragX = this.drawn[0];
        this.dragY = this.drawn[1];
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (!this.moving) {
            return false;
        }
        this.dragX += deltaX;
        this.dragY += deltaY;
        this.config.x = Math.clamp(Math.round(this.dragX), 0, this.width - 10);
        this.config.y = Math.clamp(Math.round(this.dragY), 0, this.height - 10);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.setDragging(false);
        this.moving = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float scale = this.config.scale + (float) Math.signum(scrollY) * 0.05f;
        this.config.scale = Math.clamp(Math.round(scale * 100) / 100f, HudConfig.MIN_SCALE, HudConfig.MAX_SCALE);
        return true;
    }

    @Override
    public void removed() {
        this.config.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
