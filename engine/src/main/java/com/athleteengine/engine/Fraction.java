package com.athleteengine.engine;

/** A proper fraction such as ⅓, kept exact so set arithmetic floors predictably. */
public record Fraction(int numerator, int denominator) {
  public Fraction {
    if (denominator < 1 || numerator < 0 || numerator > denominator) {
      throw new IllegalArgumentException("not a proper fraction: " + numerator + "/" + denominator);
    }
  }

  /** What is left of {@code value} after removing this share, e.g. ⅓ of 4 leaves 8/3. */
  double remainderOf(double value) {
    return value * (denominator - numerator) / denominator;
  }

  /** What is left of {@code value} after removing this share, floored, e.g. ⅓ of 4 leaves 2. */
  int flooredRemainderOf(int value) {
    return value * (denominator - numerator) / denominator;
  }
}
