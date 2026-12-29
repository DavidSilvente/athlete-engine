package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import java.util.Optional;

/**
 * R1: a hard Session with lower = high, followed by a planned Session with lower = high, exchanges
 * the planned Session with a later one of the same week with lower = low; otherwise cuts the volume
 * of its lower-body exercises. An exchange needs both the target and the partner free of an
 * accepted exchange (accepted cuts stay with their occurrence and do not prevent one), and a
 * partner already claimed in the current Evaluation is not eligible. A rejected exchange ends
 * exchanges for that occurrence, with any partner, and frees its partner for other targets; a
 * rejected volume cut ends R1 for that occurrence.
 */
final class LowerBodyClashRule implements Rule {

  @Override
  public AdjustmentRule id() {
    return AdjustmentRule.R1_LOWER_BODY_CLASH;
  }

  @Override
  public Optional<Adjustment> evaluate(RuleContext context) {
    // A rejected volume cut ends R1 for this occurrence: it is R1's last resort.
    if (!context.targetLoadsHigh(Axis.LOWER_BODY)
        || context.hasRejectedPulling(id(), Lever.CUT_VOLUME)) {
      return Optional.empty();
    }
    Optional<RecentSession> trigger = context.firstHardHighOn(Axis.LOWER_BODY);
    if (trigger.isEmpty()) {
      return Optional.empty();
    }
    String cause =
        trigger.get().describe()
            + " loaded the lower body, and "
            + context.content().type().displayName()
            + " loads it too";

    // A rejected exchange means the Athlete does not want this occurrence exchanged at all.
    if (context.settings().allows(Axis.LOWER_BODY, Lever.EXCHANGE)
        && !context.hasRejectedPulling(id(), Lever.EXCHANGE)
        && context.exchangeable(context.target())) {
      Optional<SessionExchange> exchange = exchangeWithLaterLowerBodyLightSession(context, cause);
      if (exchange.isPresent()) {
        return Optional.of(exchange.get());
      }
    }
    if (context.settings().allows(Axis.LOWER_BODY, Lever.CUT_VOLUME)) {
      return context
          .setsCut(BodyRegion.LOWER_BODY)
          .map(adjusted ->
              new VolumeCut(
                  context.target(),
                  BodyRegion.LOWER_BODY,
                  context.settings().volumeCut(),
                  adjusted,
                  id(),
                  cause + ": cut lower-body sets."));
    }
    return Optional.empty();
  }

  /**
   * An exchange with the first later lower = low occurrence of the same week, skipping partners
   * that are not exchangeable.
   */
  private Optional<SessionExchange> exchangeWithLaterLowerBodyLightSession(
      RuleContext context, String cause) {
    return context.laterInWeekLowOn(Axis.LOWER_BODY).stream()
        .filter(context::exchangeable)
        .map(partner ->
            new SessionExchange(
                context.target(),
                partner,
                id(),
                cause
                    + ": exchange it with "
                    + context.contentOf(partner).type().displayName()
                    + " on "
                    + RecentSession.dayName(partner.date())
                    + "."))
        .findFirst();
  }
}
