package tech.overtondata.lantern.arrange;

/** The position of an item in its row. The first column is 0. */
public record Cell(String itemId, int column, int columnSpan) {}
