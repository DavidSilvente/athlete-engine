package com.athleteengine.api;

import com.athleteengine.engine.PlanEditConflictException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** The API's refusals as Problem Details (RFC 9457), with the message for the Athlete. */
@RestControllerAdvice(
    assignableTypes = {
      OccurrenceApiController.class,
      PlanEditApiController.class,
      PriorityApiController.class,
      UnplannedApiController.class
    })
class ApiProblems {

  static final String UNREADABLE = "The request body could not be read.";

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail invalid(IllegalArgumentException e, HttpServletRequest request) {
    return problem(HttpStatus.BAD_REQUEST, e.getMessage(), request);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ProblemDetail unreadable(HttpServletRequest request) {
    return problem(HttpStatus.BAD_REQUEST, UNREADABLE, request);
  }

  @ExceptionHandler(NoSuchElementException.class)
  ProblemDetail notFound(NoSuchElementException e, HttpServletRequest request) {
    return problem(HttpStatus.NOT_FOUND, e.getMessage(), request);
  }

  @ExceptionHandler(IllegalStateException.class)
  ProblemDetail conflict(IllegalStateException e, HttpServletRequest request) {
    return problem(HttpStatus.CONFLICT, e.getMessage(), request);
  }

  @ExceptionHandler(PlanEditConflictException.class)
  ProblemDetail stalePlan(PlanEditConflictException e, HttpServletRequest request) {
    return problem(HttpStatus.CONFLICT, e.getMessage(), request);
  }

  private static ProblemDetail problem(
      HttpStatus status, String detail, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setType(URI.create("about:blank"));
    problem.setInstance(URI.create(request.getRequestURI()));
    return problem;
  }
}
