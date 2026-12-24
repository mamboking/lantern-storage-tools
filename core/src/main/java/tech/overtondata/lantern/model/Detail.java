package tech.overtondata.lantern.model;

/** One line of facts about an item. */
public record Detail(String label, Fact<String> text) {}
