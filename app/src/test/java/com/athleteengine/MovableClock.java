package com.athleteengine;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** A clock in Madrid that stands still at an instant until a test moves it. */
final class MovableClock extends Clock {
  private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
  private volatile Instant instant;

  MovableClock(Instant instant) {
    this.instant = instant;
  }

  void moveTo(Instant instant) {
    this.instant = instant;
  }

  @Override
  public ZoneId getZone() {
    return MADRID;
  }

  @Override
  public Clock withZone(ZoneId zone) {
    return Clock.fixed(instant, zone);
  }

  @Override
  public Instant instant() {
    return instant;
  }
}
