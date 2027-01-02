package com.athleteengine.web;

import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.SessionContent;
import java.util.Optional;

/** How the screens name a Session. */
final class Labels {

  private Labels() {}

  /** E.g. "Boxing" for a Fixed session, "Gym · Full Body" for a planned one. */
  static String title(PlannedSession planned) {
    return switch (planned) {
      case FixedSession fixed -> fixed.discipline().name();
      case PrescribedSession prescribed -> prescribed.type().displayName();
    };
  }

  /**
   * The title of an occurrence as it will be done: its Effective content's Session type, or the
   * Plan's when it has none (a Fixed session, or one outside last, this and next week).
   */
  static String title(PlannedSession planned, Optional<SessionContent> effective) {
    return effective.map(content -> content.type().displayName()).orElseGet(() -> title(planned));
  }
}
