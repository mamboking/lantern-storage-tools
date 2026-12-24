package tech.overtondata.lantern.session;

/** What happened with the last password prompt. */
public sealed interface UnlockOutcome {
  record NotAsked() implements UnlockOutcome {}

  record Cancelled() implements UnlockOutcome {}

  record Unlocked() implements UnlockOutcome {}

  record Failed(String errorText) implements UnlockOutcome {}
}
