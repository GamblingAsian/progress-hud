package dev.progresshud;

import static dev.progresshud.MenuHook.button;
import static dev.progresshud.MenuHook.heading;
import static dev.progresshud.MenuHook.number;
import static dev.progresshud.MenuHook.toggle;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** This mod's page in the MineBounds Mod Menu. Only loaded when that mod is installed. */
public final class MenuEntry implements Supplier<Map<String, Object>> {
    @Override
    public Map<String, Object> get() {
        HudConfig config = ProgressHudClient.config;
        return MenuHook.page(config::save, MenuHook.hud(() -> config.enabled, graphics -> draw(graphics, config),
                (x, y) -> move(config, x, y), steps -> config.scale = MenuHook.resized(config.scale, steps,
                        HudConfig.MIN_SCALE, HudConfig.MAX_SCALE)), List.of(
                toggle("Show HUD", () -> config.enabled, value -> config.enabled = value),
                number("Size", 50, 200, 5, "%", () -> Math.round(config.scale * 100), value -> config.scale = value / 100f),
                number("Background", 0, 100, 5, "%", () -> Math.round(config.backgroundOpacity * 100),
                        value -> config.backgroundOpacity = value / 100f),
                toggle("Mines", () -> config.showMines, value -> config.showMines = value),
                toggle("Rewards", () -> config.showRewards, value -> config.showRewards = value),
                toggle("Blocks/Min and ETA", () -> config.showRate, value -> config.showRate = value),
                toggle("Ready to claim", () -> config.showClaims, value -> config.showClaims = value),
                heading("When something is completed"),
                number("Message time", HudConfig.MIN_MESSAGE_SECONDS, HudConfig.MAX_MESSAGE_SECONDS, 1, " s",
                        () -> config.messageSeconds, value -> config.messageSeconds = value),
                number("Sound volume", 0, 100, 5, "%", () -> Math.round(config.soundVolume * 100),
                        value -> config.soundVolume = value / 100f),
                button("Test sound", () -> ProgressHudClient.playCompleted(config)),
                heading("Other"),
                toggle("Auto update", () -> Updater.settings().autoUpdate, Updater::setAutoUpdate)));
    }

    private static float[] draw(GuiGraphicsExtractor graphics, HudConfig config) {
        int[] at = HudRenderer.draw(graphics, Minecraft.getInstance().font, HudEditScreen.cardsToShow(), config);
        int[] size = HudRenderer.lastSize();
        return new float[] {at[0], at[1], size[0] * config.scale, size[1] * config.scale};
    }

    /** Stops at the edges, so the saved position is where the HUD is drawn. */
    private static void move(HudConfig config, double x, double y) {
        var window = Minecraft.getInstance().getWindow();
        int[] size = HudRenderer.lastSize();
        config.x = (int) Math.clamp(Math.round(x), 0L, Math.max(0L, window.getGuiScaledWidth() - (long) (size[0] * config.scale)));
        config.y = (int) Math.clamp(Math.round(y), 0L, Math.max(0L, window.getGuiScaledHeight() - (long) (size[1] * config.scale)));
    }
}
