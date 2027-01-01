package com.athleteengine.web;

import java.util.Optional;

/** How what the Athlete entered is read. */
final class Forms {

  private Forms() {}

  /** {@code text} as a whole number, ignoring surrounding spaces; empty when it is not one. */
  static Optional<Integer> wholeNumber(String text) {
    try {
      return Optional.of(Integer.parseInt(text.strip()));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }

  /** The effort and minutes entered to log a Session; empty when not entered. */
  record EffortAndMinutes(Optional<Integer> effort, Optional<Integer> minutes) {

    /** Why they cannot be logged, effort first; empty when both are whole numbers. */
    Optional<String> refusal() {
      if (effort.isEmpty()) {
        return Optional.of("Choose an effort on the CR-10 scale, from 0 to 10.");
      }
      if (minutes.isEmpty()) {
        return Optional.of("Enter the minutes as a whole number.");
      }
      return Optional.empty();
    }
  }
}
