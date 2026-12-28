package dev.progresshud;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Title followed by the progress lines and any extras. An active card also has an ETA, drawn at the
 * right of its last line (Blocks/Min) and ending level with the line at index progressLine.
 */
public record ProgressCard(List<Component> lines, boolean treasureMap, Component eta, int progressLine) {
    public ProgressCard(List<Component> lines) {
        this(lines, false, null, 0);
    }
}
