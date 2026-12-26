package dev.progresshud;

import net.minecraft.network.chat.Component;

import java.util.List;

/** Title followed by the three progress lines, plus the mines line if the item has one. */
public record ProgressCard(List<Component> lines) {
}
