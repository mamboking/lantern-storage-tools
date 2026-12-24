package tech.overtondata.lantern.session;

import java.time.LocalTime;
import java.util.Optional;
import tech.overtondata.lantern.view.StorageView;

/**
 * What a front end shows now.
 *
 * @param unlockedAt the time of the last read with root. Empty while the details are locked.
 */
public record SessionState(
    StorageView storageView, Optional<LocalTime> unlockedAt, UnlockOutcome unlockOutcome) {}
