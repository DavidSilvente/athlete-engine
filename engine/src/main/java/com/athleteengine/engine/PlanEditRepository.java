package com.athleteengine.engine;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Append-only editing of the recurring Plan, using the base snapshot as a compare-and-set token.
 */
public interface PlanEditRepository extends PlanRepository {

  /**
   * Appends and returns the stored snapshot only if the latest stored version matches {@code base}
   * (empty for no history). Read the Athlete's clock inside the atomic check and append. Use the
   * first microsecond at or after that reading, which must be strictly after the base.
   *
   * @throws PlanEditConflictException when the base or effective time is no longer usable
   */
  PlanVersion appendEdit(
      AthleteId athlete, Optional<LocalDateTime> base, Plan proposed, Clock clock);
}
