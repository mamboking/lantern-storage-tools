package tech.overtondata.lantern.model;

/** A place in the file tree, and the folder of the filesystem that appears there. */
public record Mount(String mountPoint, String folder) {}
