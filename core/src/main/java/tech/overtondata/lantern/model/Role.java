package tech.overtondata.lantern.model;

/** What an item does, for all technologies. A switch over a role has no default branch. */
public enum Role {
  DISK,
  PARTITION,
  ENCRYPTION,
  ARRAY,
  POOL_MEMBER,
  POOL,
  VOLUME,
  FILESYSTEM,
  UNUSED_SPACE,
  UNSUPPORTED
}
