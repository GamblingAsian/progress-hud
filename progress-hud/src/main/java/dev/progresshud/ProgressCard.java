package dev.progresshud;

import net.minecraft.network.chat.Component;

import java.util.List;

/** Title followed by the three progress lines. */
public record ProgressCard(List<Component> lines) {
}
