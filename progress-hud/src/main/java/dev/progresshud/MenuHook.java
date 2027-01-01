package dev.progresshud;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Builds what the MineBounds Mod Menu reads through the "gamblingasian:menu" entrypoint. Only plain Java types cross
 * over, so neither mod needs the other. The format is described in the README of GamblingAsian/minebounds-mod-menu.
 */
final class MenuHook {
    private static final String MOVE_SCREEN = "io.github.mineboundsmenu.MoveHudsScreen";

    private MenuHook() { }

    /** True while the menu's screen for moving HUDs is open. It draws the HUD itself. */
    static boolean moving() {
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen != null && screen.getClass().getName().equals(MOVE_SCREEN);
    }

    static Map<String, Object> heading(String name) {
        return Map.of("type", "heading", "name", name);
    }

    static Map<String, Object> toggle(String name, Supplier<Boolean> get, Consumer<Boolean> set) {
        return Map.of("type", "toggle", "name", name, "get", get, "set", set);
    }

    /** One of several options. get and set use the option's place in the list; -1 is none of them. */
    static Map<String, Object> choice(String name, List<String> options, Supplier<Integer> get, Consumer<Integer> set) {
        return Map.of("type", "choice", "name", name, "options", options, "get", get, "set", set);
    }

    static Map<String, Object> number(String name, int min, int max, int step, String unit, Supplier<Integer> get,
            Consumer<Integer> set) {
        return Map.of("type", "number", "name", name, "min", min, "max", max, "step", step, "unit", unit,
                "get", get, "set", set);
    }

    static Map<String, Object> button(String name, Runnable run) {
        return Map.of("type", "button", "name", name, "run", run);
    }

    /** Opens another screen, which gets the menu as its parent. */
    static Map<String, Object> screen(String name, Function<Screen, Screen> open) {
        Function<Object, Object> plain = parent -> open.apply((Screen) parent);
        return Map.of("type", "screen", "name", name, "open", plain);
    }

    /**
     * A HUD that can be dragged. draw returns its x, y, width and height on the screen, move gets the new left and top
     * edge, and resize gets how many steps larger or smaller.
     */
    static Map<String, Object> hud(Supplier<Boolean> shown, Function<GuiGraphicsExtractor, float[]> draw,
            BiConsumer<Double, Double> move, Consumer<Integer> resize) {
        Function<Object, float[]> plain = graphics -> draw.apply((GuiGraphicsExtractor) graphics);
        return Map.of("shown", shown, "draw", plain, "move", move, "resize", resize);
    }

    static Map<String, Object> page(Runnable save, Map<String, Object> hud, List<Map<String, Object>> settings) {
        Map<String, Object> page = new HashMap<>(Map.of("save", save, "settings", settings));

        if (hud != null) {
            page.put("hud", hud);
        }

        return page;
    }

    static float resized(float scale, int steps, float min, float max) {
        return Math.clamp(Math.round(scale * 20 + steps) / 20f, min, max);
    }
}
