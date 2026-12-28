package dev.progresshud;

import java.util.List;
import java.util.stream.Collectors;

/** Reads Progress HUD's package-private state. */
public final class ProgressPeek {
    private ProgressPeek() {
    }

    /** One string per card, with its lines separated by " | ". */
    public static List<String> cards() {
        return ProgressHudClient.cards().stream().map(card -> card.lines().stream()
                .map(line -> line.getString()).collect(Collectors.joining(" | "))
                + (card.eta() == null ? "" : " | " + card.eta().getString())).toList();
    }
}
