package com.athleteengine.web;

import java.util.Optional;

/** How the pages read what the Athlete typed into a form. */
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
}
