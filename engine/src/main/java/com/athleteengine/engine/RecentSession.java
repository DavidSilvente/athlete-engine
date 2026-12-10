package com.athleteengine.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.Locale;

/** A Session inside the look-back window, fully logged, as the rules see it. */
record RecentSession(LocalDateTime start, SessionType type, int effort) {

  /** E.g. "Boxing · Conditioning at effort 8 on Thu 09:00". */
  String describe() {
    return type.displayName()
        + " at effort "
        + effort
        + " on "
        + dayName(start.toLocalDate())
        + " "
        + start.toLocalTime();
  }

  static String dayName(LocalDate date) {
    return date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
  }
}
