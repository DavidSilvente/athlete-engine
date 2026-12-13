package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;

/**
 * R1: a hard Session with lower = high, followed by a planned Session with lower = high, exchanges
 * the planned Session with a later one of the same week with lower = low; otherwise cuts the volume
 * of its lower-body exercises. A partner already claimed in the current Evaluation is not eligible.
 */
final class LowerBodyClashRule implements Rule {

  @Override
  public AdjustmentRule id() {
    return AdjustmentRule.R1_LOWER_BODY_CLASH;
  }

  @Override
  public Optional<Adjustment> evaluate(RuleContext context) {
    if (!context.targetLoadsHigh(Axis.LOWER_BODY)) {
      return Optional.empty();
    }
    Optional<RecentSession> trigger = context.firstHardHighOn(Axis.LOWER_BODY);
    if (trigger.isEmpty()) {
      return Optional.empty();
    }
    String cause =
        trigger.get().describe()
            + " loaded the lower body, and "
            + context.planned().type().displayName()
            + " loads it too";

    if (context.settings().allows(Axis.LOWER_BODY, Lever.EXCHANGE)) {
      Optional<SessionOccurrence> partner = laterLowerBodyLightSession(context);
      if (partner.isPresent()) {
        PrescribedSession partnerSession = (PrescribedSession) partner.get().planned();
        return Optional.of(
            new SessionExchange(
                context.target(),
                partner.get(),
                id(),
                cause
                    + ": exchange it with "
                    + partnerSession.type().displayName()
                    + " on "
                    + RecentSession.dayName(partner.get().date())
                    + "."));
      }
    }
    if (context.settings().allows(Axis.LOWER_BODY, Lever.CUT_VOLUME)) {
      return context
          .setsCut(BodyRegion.LOWER_BODY)
          .map(adjusted ->
              new VolumeCut(context.target(), adjusted, id(), cause + ": cut lower-body sets."));
    }
    return Optional.empty();
  }

  private static Optional<SessionOccurrence> laterLowerBodyLightSession(RuleContext context) {
    SessionOccurrence target = context.target();
    LocalDate sunday = target.date().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    return context.occurrences().stream()
        .filter(s -> s.start().isAfter(target.start()) && !s.date().isAfter(sunday))
        .filter(s ->
            s.planned() instanceof PrescribedSession p
                && p.type().demandProfile().lowerBody() == Level.LOW)
        .filter(s -> !context.claimedPartners().contains(s))
        .findFirst();
  }
}
