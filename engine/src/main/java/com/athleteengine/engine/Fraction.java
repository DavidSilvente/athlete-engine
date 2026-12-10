package com.athleteengine.engine;

/** A proper fraction such as ⅓, kept exact so set arithmetic floors predictably. */
public record Fraction(int numerator, int denominator) {
  public Fraction {
    if (denominator < 1 || numerator < 0 || numerator > denominator) {
      throw new IllegalArgumentException("not a proper fraction: " + numerator + "/" + denominator);
    }
  }
}
