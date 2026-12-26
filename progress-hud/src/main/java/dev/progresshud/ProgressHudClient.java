package dev.progresshud;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public class ProgressHudClient
implements ClientModInitializer {
    private static final String MOD_ID = "progresshud";
    private static final int SCAN_INTERVAL_TICKS = 5;
    private static List<ProgressCard> cards = List.of();
    private final ActiveTracker tracker = new ActiveTracker();
    private final RateMeter contractMeter = new RateMeter();
    private final RateMeter mapMeter = new RateMeter();
    private HudConfig config;
    private KeyMapping toggleKey;
    private KeyMapping editKey;
    private int ticks;

    static List<ProgressCard> cards() {
        return cards;
    }

    public void onInitializeClient() {
        this.config = HudConfig.load();
        KeyMapping.Category category = KeyMapping.Category.register((Identifier)ProgressHudClient.id("main"));
        this.toggleKey = KeyMappingHelper.registerKeyMapping((KeyMapping)new KeyMapping("key.progresshud.toggle", InputConstants.Type.KEYBOARD, 11, category));
        this.editKey = KeyMappingHelper.registerKeyMapping((KeyMapping)new KeyMapping("key.progresshud.edit", InputConstants.Type.KEYBOARD, 13, category));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.attachElementBefore((Identifier)VanillaHudElements.CHAT, (Identifier)ProgressHudClient.id("cards"), this::extractHud);
    }

    private void tick(Minecraft client) {
        while (this.toggleKey.consumeClick()) {
            this.config.enabled = !this.config.enabled;
            this.config.save();
        }
        while (this.editKey.consumeClick()) {
            if (client.player == null || client.gui.screen() != null) continue;
            client.gui.setScreen((Screen)new HudEditScreen(this.config));
        }
        if (client.player == null) {
            cards = List.of();
            this.tracker.reset();
            this.contractMeter.reset();
            this.mapMeter.reset();
        } else if (++this.ticks % SCAN_INTERVAL_TICKS == 0) {
            cards = ItemScanner.scan((Player)client.player, this.tracker, this.contractMeter, this.mapMeter);
        }
    }

    private void extractHud(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!this.config.enabled || cards.isEmpty() || client.debugEntries.isOverlayVisible() || client.gui.screen() instanceof HudEditScreen) {
            return;
        }
        HudRenderer.draw(graphics, client.font, cards, this.config);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath((String)MOD_ID, (String)path);
    }
}

