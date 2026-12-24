package tech.overtondata.lantern.view;

import java.util.Optional;

/** A place on the opening screen. */
public record PlaceTile(
    String itemId,
    String name,
    String mountPointsText,
    Optional<UsageBar> usageBar,
    String usageText,
    String footer,
    String dangerText,
    String lockedText,
    String accessibleText) {}
