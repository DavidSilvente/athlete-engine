package com.athleteengine.api;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.NewSessionTypeForm;
import com.athleteengine.web.UnplannedLogger;
import com.athleteengine.web.UnplannedLogger.SessionTypeOption;
import com.athleteengine.web.UnplannedLogger.UnplannedView;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Logging, correcting and removing an Unplanned session (docs/api/unplanned.md). */
@RestController
@RequestMapping("/api/sessions/unplanned")
class UnplannedApiController {

  /** A longer year is one no Session can start in. */
  private static final String ONE = "/{date:\\d{4}-\\d{2}-\\d{2}}/{time}";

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
    unplanned.log(
        athlete,
        Optional.ofNullable(request.date()),
        Optional.ofNullable(request.time()),
        Optional.ofNullable(request.effort()),
        Optional.ofNullable(request.minutes()),
        request.listedType(),
        request.newType());
    return form(athlete);
  }

  /** The Unplanned session starting then: at most one starts in each minute. */
  @GetMapping(ONE)
  UnplannedView one(
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @PathVariable("time") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time) {
    return unplanned.view(athletes.soleAthlete(), date.atTime(time));
  }

  /** Replaces it, and answers it as it is now: its start may be another. */
  @PostMapping(ONE + "/correct")
  UnplannedView correct(
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @PathVariable("time") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time,
      @RequestBody LogRequest request) {
    return unplanned.correct(
        athletes.soleAthlete(),
        date.atTime(time),
        Optional.ofNullable(request.date()),
        Optional.ofNullable(request.time()),
        Optional.ofNullable(request.effort()),
        Optional.ofNullable(request.minutes()),
        request.listedType(),
        request.newType());
  }

  /** Deletes it, and answers what it was. */
  @PostMapping(ONE + "/remove")
  UnplannedView remove(
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @PathVariable("time") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time) {
    return unplanned.remove(athletes.soleAthlete(), date.atTime(time));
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
      @Nullable NewSessionType newSessionType) {

    Optional<String> listedType() {
      return Optional.ofNullable(sessionType).filter(value -> !value.isBlank());
    }

    NewSessionTypeForm newType() {
      NewSessionType type = newSessionType;
      return type == null
          ? new NewSessionTypeForm(null, null, null, null, null)
          : new NewSessionTypeForm(
              type.discipline(),
              type.name(),
              type.systemic(),
              type.lowerBody(),
              type.upperBodyImpact());
    }
  }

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
