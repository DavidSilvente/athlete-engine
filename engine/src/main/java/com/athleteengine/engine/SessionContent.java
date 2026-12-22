package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * What a non-fixed Session occurrence holds: its Session type and Prescription. It starts as the
 * Plan's; accepted Adjustments change it for that occurrence only, never the Plan.
 */
public record SessionContent(SessionType type, Prescription prescription) {
  public SessionContent {
    requireNonNull(type);
    requireNonNull(prescription);
  }

  static SessionContent planned(PrescribedSession planned) {
    return new SessionContent(planned.type(), planned.prescription());
  }

  SessionContent withPrescription(Prescription newPrescription) {
    return new SessionContent(type, newPrescription);
  }
}
