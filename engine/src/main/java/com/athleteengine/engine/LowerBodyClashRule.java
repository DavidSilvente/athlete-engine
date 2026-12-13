package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * R1: a hard Session with lower = high, followed by a planned Session with lower = high, exchanges
 * the planned Session with a later one of the same week with lower = low; otherwise cuts the volume
 * of its lower-body exercises. A partner already claimed in the current Evaluation is not eligible.
 */
final class LowerBodyClashRule {

  Optional<Adjustment> evaluate(
      SessionOccurrence target,
      List<RecentSession> hard,
      List<SessionOccurrence> occurrences,
      Set<SessionOccurrence> claimedPartners,
      RuleSettings settings) {
    PrescribedSession planned = (PrescribedSession) target.planned();
    if (planned.type().demandProfile().lowerBody() != Level.HIGH) {
      return Optional.empty();
    }
    Optional<RecentSession> trigger =
        hard.stream().filter(s -> s.type().demandProfile().lowerBody() == Level.HIGH).findFirst();
    if (trigger.isEmpty()) {
      return Optional.empty();
    }
    String cause =
        trigger.get().describe()
            + " loaded the lower body, and "
            + planned.type().displayName()
            + " loads it too";

    if (settings.allows(Axis.LOWER_BODY, Lever.EXCHANGE)) {
      Optional<SessionOccurrence> partner =
          laterLowerBodyLightSession(target, occurrences, claimedPartners);
      if (partner.isPresent()) {
        PrescribedSession partnerSession = (PrescribedSession) partner.get().planned();
        return Optional.of(
            new SessionExchange(
                target,
                partner.get(),
                AdjustmentRule.R1_LOWER_BODY_CLASH,
                cause
                    + ": exchange it with "
                    + partnerSession.type().displayName()
                    + " on "
                    + RecentSession.dayName(partner.get().date())
                    + "."));
      }
    }
    if (settings.allows(Axis.LOWER_BODY, Lever.CUT_VOLUME)) {
      Prescription adjusted = cutLowerBodySets(planned.prescription(), settings.volumeCut());
      // A cut that changes no exercise's sets is no Adjustment at all.
      if (!adjusted.equals(planned.prescription())) {
        return Optional.of(
            new VolumeCut(
                target,
                adjusted,
                AdjustmentRule.R1_LOWER_BODY_CLASH,
                cause + ": cut lower-body sets."));
      }
    }
    return Optional.empty();
  }

  private static Optional<SessionOccurrence> laterLowerBodyLightSession(
      SessionOccurrence target,
      List<SessionOccurrence> occurrences,
      Set<SessionOccurrence> claimedPartners) {
    LocalDate sunday = target.date().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    return occurrences.stream()
        .filter(s -> s.start().isAfter(target.start()) && !s.date().isAfter(sunday))
        .filter(s ->
            s.planned() instanceof PrescribedSession p
                && p.type().demandProfile().lowerBody() == Level.LOW)
        .filter(s -> !claimedPartners.contains(s))
        .findFirst();
  }

  /**
   * Each lower-body exercise keeps {@code max(1, ⌊sets × (1 − cut)⌋)} sets; with a ⅓ cut, 4 → 2 and
   * 2 → 1.
   */
  private static Prescription cutLowerBodySets(Prescription prescription, Fraction cut) {
    return new Prescription(
        prescription.exercises().stream()
            .map(exercise ->
                exercise.region() == BodyRegion.LOWER_BODY
                    ? exercise.withSets(
                        Math.max(
                            1,
                            exercise.sets()
                                * (cut.denominator() - cut.numerator())
                                / cut.denominator()))
                    : exercise)
            .toList());
  }
}
