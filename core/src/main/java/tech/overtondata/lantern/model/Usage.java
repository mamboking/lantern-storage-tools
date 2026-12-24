package tech.overtondata.lantern.model;

/** How full something is. The free bytes can be less than total minus used. */
public record Usage(long usedBytes, long totalBytes, long freeBytes) {
  /** The used part in percent, rounded down. */
  public int percent() {
    return totalBytes == 0 ? 0 : (int) (usedBytes * 100 / totalBytes);
  }
}
