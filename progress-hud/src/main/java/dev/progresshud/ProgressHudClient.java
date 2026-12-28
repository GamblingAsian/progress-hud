package dev.progresshud;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class ProgressHudClient
implements ClientModInitializer {
    private static final String MOD_ID = "progresshud";
    private static final int SCAN_INTERVAL_TICKS = 5;
    private static List<ProgressCard> cards = List.of();
    private final List<Alert> alerts = new ArrayList<>();
    private final ActiveTracker tracker = new ActiveTracker();
    private final RateMeter contractMeter = new RateMeter();
    private final RateMeter mapMeter = new RateMeter();
    private final Updater updater = new Updater();
    private volatile String updateNotice;
    private HudConfig config;
    private KeyMapping toggleKey;
    private KeyMapping editKey;
    private KeyMapping finderKey;
    /** What /findblock searches for. It waits for a tick, because the chat closes after the command runs. */
    private String findBlock;
    private int ticks;

    static List<ProgressCard> cards() {
        return cards;
    }

    public void onInitializeClient() {
        this.config = HudConfig.load();
        KeyMapping.Category category = KeyMapping.Category.register((Identifier)ProgressHudClient.id("main"));
        this.toggleKey = KeyMappingHelper.registerKeyMapping((KeyMapping)new KeyMapping("key.progresshud.toggle", InputConstants.Type.KEYBOARD, 11, category));
        this.editKey = KeyMappingHelper.registerKeyMapping((KeyMapping)new KeyMapping("key.progresshud.edit", InputConstants.Type.KEYBOARD, 13, category));
        this.finderKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.progresshud.finder", InputConstants.KEY_M, category));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("findblock").executes(command -> {
                    this.findBlock = "";
                    return 1;
                }).then(ClientCommands.argument("block", StringArgumentType.greedyString()).executes(command -> {
                    this.findBlock = StringArgumentType.getString(command, "block");
                    return 1;
                }))));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("updatetreasure").executes(command -> {
                    var source = command.getSource();
                    source.sendFeedback(Component.literal("Checking for a Progress HUD update..."));
                    this.updater.check((message, downloaded) -> Minecraft.getInstance()
                            .execute(() -> source.sendFeedback(Component.literal(message))));
                    return 1;
                })));
        if (Updater.settings().autoUpdate) {
            this.updater.check((message, downloaded) -> {
                if (downloaded) {
                    this.updateNotice = message;
                }
            });
        }
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String name = ProgressLines.completedName(ChatFormatting.stripFormatting(message.getString()));
            if (name != null && this.showAlert(Component.literal(name + " Completed!!!")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)) && this.config.enabled) {
                ProgressHudClient.playCompleted(this.config);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.attachElementBefore((Identifier)VanillaHudElements.CHAT, (Identifier)ProgressHudClient.id("cards"), this::extractHud);
    }

    private void tick(Minecraft client) {
        // The launch check can finish on the title screen, so its notice waits until the game is in view.
        String notice = this.updateNotice;
        if (notice != null && client.player != null && client.gui.screen() == null) {
            this.updateNotice = null;
            this.showAlert(Component.literal(notice).withStyle(ChatFormatting.GREEN));
        }
        while (this.toggleKey.consumeClick()) {
            this.config.enabled = !this.config.enabled;
            this.config.save();
        }
        while (this.editKey.consumeClick()) {
            if (client.player == null || client.gui.screen() != null) continue;
            client.gui.setScreen((Screen)new HudEditScreen(this.config));
        }
        while (this.finderKey.consumeClick()) {
            if (client.player == null || client.gui.screen() != null) continue;
            client.gui.setScreen(new BlockFinderScreen(ProgressHudClient.blockOnMap(client.player)));
        }
        if (this.findBlock != null && client.player != null && client.gui.screen() == null) {
            client.gui.setScreen(new BlockFinderScreen(this.findBlock));
            this.findBlock = null;
        }
        if (client.player == null) {
            this.findBlock = null;
            cards = List.of();
            this.tracker.reset();
            this.contractMeter.reset();
            this.mapMeter.reset();
            this.alerts.clear();
        } else if (++this.ticks % SCAN_INTERVAL_TICKS == 0) {
            cards = ItemScanner.scan((Player)client.player, this.tracker, this.contractMeter, this.mapMeter, this.config);
        }
    }

    /** The block that the first Elder Treasure Map in the inventory asks for, or "". */
    private static String blockOnMap(Player player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); ++slot) {
            ItemStack stack = player.getInventory().getItem(slot);
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            String block = BlockFinderScreen.finder().blockOnMap(ChatFormatting.stripFormatting(stack.getHoverName().getString()),
                    lore.styledLines().stream().map(line -> ChatFormatting.stripFormatting(line.getString())).toList());
            if (!block.isEmpty()) {
                return block;
            }
        }
        return "";
    }

    private void extractHud(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!this.config.enabled || client.debugEntries.isOverlayVisible() || client.gui.screen() instanceof HudEditScreen
                || client.gui.screen() instanceof BlockFinderScreen) {
            return;
        }
        if (!cards.isEmpty()) {
            HudRenderer.draw(graphics, client.font, cards, this.config);
        }
        long now = System.nanoTime() / 1_000_000L;
        this.alerts.removeIf(alert -> now >= alert.until());
        if (!this.alerts.isEmpty()) {
            HudRenderer.drawAlerts(graphics, client.font, this.alerts.stream().map(Alert::text).toList());
        }
    }

    static void playCompleted(HudConfig config) {
        if (config.soundVolume > 0) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PLAYER_LEVELUP), 1.0f, config.soundVolume));
        }
    }

    /** Returns false if the same message was already showing, in which case its time restarts. */
    private boolean showAlert(Component text) {
        long now = System.nanoTime() / 1_000_000L;
        this.alerts.removeIf(alert -> now >= alert.until());
        boolean repeated = this.alerts.removeIf(alert -> alert.text().getString().equals(text.getString()));
        this.alerts.add(new Alert(text, now + this.config.messageSeconds * 1000L));
        return !repeated;
    }

    private record Alert(Component text, long until) {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath((String)MOD_ID, (String)path);
    }
}

