package tech.overtondata.lantern.model;

/** Something that the app could not read. The error text comes from the tool. */
public record Problem(String message, String errorText) {}
