package dev.progresshud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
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

    public HudEditScreen(HudConfig config) {
        super(Component.translatable("screen.progresshud.edit"));
        this.config = config;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        List<ProgressCard> cards = ProgressHudClient.cards();
        HudRenderer.draw(graphics, this.font, cards.isEmpty() ? SAMPLE : cards, this.config);
        graphics.centeredText(this.font, this.title, this.width / 2, this.height / 2, 0xFFFFFFFF);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // No blur or dimming, so the HUD can be placed against the real game view.
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Returning true makes this screen receive the drag events that follow.
        this.setDragging(true);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        this.config.x = Math.clamp((int) Math.round(this.config.x + dragX), 0, this.width - 10);
        this.config.y = Math.clamp((int) Math.round(this.config.y + dragY), 0, this.height - 10);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.setDragging(false);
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
