package dev.progresshud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/** Settings, opened from the move / resize screen. The HUD stays visible behind it, so changes show at once. */
public class HudSettingsScreen extends Screen {
    private static final int WIDTH = 150;
    private static final int HEIGHT = 20;
    private static final int GAP = 4;

    private final Screen parent;
    private final HudConfig config;
    private int added;

    public HudSettingsScreen(Screen parent, HudConfig config) {
        super(Component.translatable("screen.progresshud.settings"));
        this.parent = parent;
        this.config = config;
    }

    @Override
    protected void init() {
        this.added = 0;
        this.slider("message", HudConfig.MIN_MESSAGE_SECONDS, HudConfig.MAX_MESSAGE_SECONDS, 1,
                this.config.messageSeconds, value -> value(value + "s"), value -> this.config.messageSeconds = (int) value);
        this.slider("background", 0, 100, 5, this.config.backgroundOpacity * 100,
                HudSettingsScreen::percent, value -> this.config.backgroundOpacity = (float) value / 100);
        this.slider("volume", 0, 100, 5, this.config.soundVolume * 100,
                HudSettingsScreen::percent, value -> this.config.soundVolume = (float) value / 100);
        this.addRenderableWidget(Button.builder(Component.translatable("option.progresshud.test"),
                button -> ProgressHudClient.playCompleted(this.config)).bounds(this.nextX(), this.nextY(), WIDTH, HEIGHT).build());
        this.added++;
        this.toggle("mines", this.config.showMines, value -> this.config.showMines = value);
        this.toggle("rewards", this.config.showRewards, value -> this.config.showRewards = value);
        this.toggle("rate", this.config.showRate, value -> this.config.showRate = value);
        this.toggle("claims", this.config.showClaims, value -> this.config.showClaims = value);
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds((this.width - WIDTH) / 2, this.nextY() + GAP, WIDTH, HEIGHT).build());
    }

    private int nextX() {
        return this.width / 2 + (this.added % 2 == 0 ? -WIDTH - GAP / 2 : GAP / 2);
    }

    private int nextY() {
        return this.height / 2 - 50 + this.added / 2 * (HEIGHT + GAP);
    }

    private void toggle(String key, boolean current, Consumer<Boolean> save) {
        this.addRenderableWidget(CycleButton.onOffBuilder(current).create(this.nextX(), this.nextY(), WIDTH, HEIGHT,
                Component.translatable("option.progresshud." + key), (button, value) -> save.accept(value)));
        this.added++;
    }

    private void slider(String key, int min, int max, int step, double current,
                        DoubleFunction<Component> format, DoubleConsumer save) {
        this.addRenderableWidget(new Slider(this.nextX(), this.nextY(), key, min, max, step, current, format, save));
        this.added++;
    }

    private static Component value(String text) {
        return Component.literal(text.replace(".0", ""));
    }

    private static Component percent(double value) {
        return value == 0 ? CommonComponents.OPTION_OFF : value(value + "%");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, this.height / 2 - 68, 0xFFFFFFFF);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // Only a panel behind the options, so the HUD can still be seen while it is changed.
        graphics.fill(this.width / 2 - WIDTH - 10, this.height / 2 - 76, this.width / 2 + WIDTH + 10, this.height / 2 + 78, 0xC0000000);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public void removed() {
        this.config.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** A slider over whole steps between min and max. */
    private static final class Slider extends AbstractSliderButton {
        private final String key;
        private final int min;
        private final int max;
        private final int step;
        private final DoubleFunction<Component> format;
        private final DoubleConsumer save;

        Slider(int x, int y, String key, int min, int max, int step, double current,
               DoubleFunction<Component> format, DoubleConsumer save) {
            super(x, y, WIDTH, HEIGHT, Component.empty(), Math.clamp((current - min) / (max - min), 0.0, 1.0));
            this.key = key;
            this.min = min;
            this.max = max;
            this.step = step;
            this.format = format;
            this.save = save;
            this.updateMessage();
        }

        private double chosen() {
            return this.min + Math.round(this.value * (this.max - this.min) / this.step) * (double) this.step;
        }

        @Override
        protected void updateMessage() {
            this.setMessage(CommonComponents.optionNameValue(
                    Component.translatable("option.progresshud." + this.key), this.format.apply(this.chosen())));
        }

        @Override
        protected void applyValue() {
            this.save.accept(this.chosen());
        }
    }
}
