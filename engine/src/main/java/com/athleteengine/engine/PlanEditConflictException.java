package com.athleteengine.engine;

/** A Plan edit did not save; the client can reload the current Plan before trying again. */
public final class PlanEditConflictException extends RuntimeException {

  public enum Reason {
    STALE_BASE,
    EFFECTIVE_TIME_NOT_AVAILABLE
  }

  private final Reason reason;

  public PlanEditConflictException(Reason reason) {
    super(
        switch (reason) {
          case STALE_BASE -> "The Plan has changed. Reload it before saving.";
          case EFFECTIVE_TIME_NOT_AVAILABLE ->
              "A Plan edit cannot start at this time. Try again later.";
        });
    this.reason = reason;
  }

  public Reason reason() {
    return reason;
  }
}
