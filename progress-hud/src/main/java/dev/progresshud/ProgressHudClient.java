package dev.progresshud;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.List;

public class ProgressHudClient implements ClientModInitializer {
    private static final String MOD_ID = "progresshud";
    private static final int SCAN_INTERVAL_TICKS = 5;

    private static List<ProgressCard> cards = List.of();

    private final ActiveTracker tracker = new ActiveTracker();
    private final RateMeter meter = new RateMeter();
    private HudConfig config;
    private KeyMapping toggleKey;
    private KeyMapping editKey;
    private int ticks;

    static List<ProgressCard> cards() {
        return cards;
    }

    @Override
    public void onInitializeClient() {
        config = HudConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(id("main"));
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.progresshud.toggle", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category));
        editKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.progresshud.edit", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, category));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);

        // Attaching before chat keeps the vanilla "hide GUI" (F1) behaviour and draws under chat.
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("cards"), this::extractHud);
    }

    private void tick(Minecraft client) {
        while (toggleKey.consumeClick()) {
            config.enabled = !config.enabled;
            config.save();
        }
        while (editKey.consumeClick()) {
            if (client.player != null && client.gui.screen() == null) {
                client.gui.setScreen(new HudEditScreen(config));
            }
        }

        if (client.player == null) {
            cards = List.of();
            tracker.reset();
            meter.reset();
        } else if (++ticks % SCAN_INTERVAL_TICKS == 0) {
            cards = ItemScanner.scan(client.player, tracker, meter);
        }
    }

    private void extractHud(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!config.enabled
                || cards.isEmpty()
                || client.debugEntries.isOverlayVisible()
                || client.gui.screen() instanceof HudEditScreen) {
            return;
        }
        HudRenderer.draw(graphics, client.font, cards, config);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
