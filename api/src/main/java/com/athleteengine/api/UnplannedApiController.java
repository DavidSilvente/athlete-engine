package com.athleteengine.api;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.NewSessionTypeForm;
import com.athleteengine.web.UnplannedLogger;
import com.athleteengine.web.UnplannedLogger.SessionTypeOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Logging an Unplanned session (docs/api/unplanned.md), under the same rules as its page. */
@RestController
@RequestMapping("/api/sessions/unplanned")
class UnplannedApiController {

  private final AthleteRepository athletes;
  private final UnplannedLogger unplanned;

  UnplannedApiController(AthleteRepository athletes, UnplannedLogger unplanned) {
    this.athletes = athletes;
    this.unplanned = unplanned;
  }

  /** What the empty form offers: the start now, the Session types and the Disciplines. */
  @GetMapping
  FormBody form() {
    return form(athletes.soleAthlete());
  }

  /** Logs the Unplanned session and answers what the next one is offered. */
  @PostMapping
  FormBody log(@RequestBody LogRequest request) {
    AthleteId athlete = athletes.soleAthlete();
    NewSessionType type = request.newSessionType();
    unplanned.log(
        athlete,
        Optional.ofNullable(request.date()),
        Optional.ofNullable(request.time()),
        Optional.ofNullable(request.effort()),
        Optional.ofNullable(request.minutes()),
        Optional.ofNullable(request.sessionType()).filter(value -> !value.isBlank()),
        type == null
            ? new NewSessionTypeForm(null, null, null, null, null)
            : new NewSessionTypeForm(
                type.discipline(),
                type.name(),
                type.systemic(),
                type.lowerBody(),
                type.upperBodyImpact()));
    return form(athlete);
  }

  private FormBody form(AthleteId athlete) {
    LocalDateTime now = unplanned.now();
    return new FormBody(
        now.toLocalDate(),
        now.toLocalTime().toString(),
        unplanned.sessionTypes(athlete),
        unplanned.disciplines(athlete));
  }

  record LogRequest(
      @Nullable String date,
      @Nullable String time,
      @Nullable Integer effort,
      @Nullable Integer minutes,
      @Nullable String sessionType,
      @Nullable NewSessionType newSessionType) {}

  record NewSessionType(
      @Nullable String discipline,
      @Nullable String name,
      @Nullable String systemic,
      @Nullable String lowerBody,
      @Nullable String upperBodyImpact) {}

  record FormBody(
      LocalDate date,
      String time,
      List<SessionTypeOption> sessionTypes,
      List<String> disciplines) {}
}
