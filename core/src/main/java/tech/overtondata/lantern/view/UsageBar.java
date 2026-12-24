package tech.overtondata.lantern.view;

/** How full something is, as a bar. The fraction goes from 0 to 1. */
public record UsageBar(double usedFraction, String text, boolean almostFull) {}
