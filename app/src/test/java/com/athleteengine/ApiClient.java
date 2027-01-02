package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The signed-in Athlete's calls to the JSON API. */
record ApiClient(MockMvcTester mvc) {

  /** The body at {@code uri}, which must answer 200. */
  String get(String uri) {
    MvcTestResult result = mvc.get().uri(uri).with(user("athlete")).exchange();
    assertThat(result).hasStatusOk();
    return text(result);
  }

  MvcTestResult post(String uri, Object body) {
    return mvc.post()
        .uri(uri)
        .with(user("athlete"))
        .with(csrf())
        .contentType(MediaType.APPLICATION_JSON)
        .content(Configuration.defaultConfiguration().jsonProvider().toJson(body))
        .exchange();
  }

  MvcTestResult log(String occurrence, String type, int effort) {
    return post(occurrence + "/log", Map.of("effort", effort, "minutes", 60, "sessionType", type));
  }

  MvcTestResult skip(String occurrence) {
    return post(occurrence + "/skip", Map.of());
  }

  /** The key of the one proposal with {@code lever} that changes {@code occurrence}. */
  Object key(String occurrence, String lever) {
    List<Object> keys =
        JsonPath.read(
            get(occurrence), "$.adjustments.forThis[?(@.key.lever == '" + lever + "')].key");
    assertThat(keys).hasSize(1);
    return keys.getFirst();
  }

  MvcTestResult accept(String occurrence, Object key) {
    return post(occurrence + "/adjustments/accept", Map.of("key", key));
  }

  void accept(String occurrence, String lever) {
    assertThat(accept(occurrence, key(occurrence, lever))).hasStatusOk();
  }

  /** The Prescription in {@code occurrence}, a body, each dose as in "4 × 80%" or "3 × RIR 2". */
  static List<String> doses(String occurrence) {
    return JsonPath.<List<Map<String, Object>>>read(occurrence, "$.prescription").stream()
        .map(ApiClient::dose)
        .toList();
  }

  /** An exercise as {@link #doses} gives it, after its name. */
  static List<String> exercises(String occurrence) {
    return JsonPath.<List<Map<String, Object>>>read(occurrence, "$.prescription").stream()
        .map(exercise -> exercise.get("name") + ": " + dose(exercise))
        .toList();
  }

  private static String dose(Map<String, Object> exercise) {
    Object percent = exercise.get("percent");
    return exercise.get("sets")
        + " × "
        + (percent == null
            ? "RIR " + exercise.get("reserve")
            : BigDecimal.valueOf(((Number) percent).doubleValue())
                    .stripTrailingZeros()
                    .toPlainString()
                + "%");
  }

  static String text(MvcTestResult result) {
    return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
  }
}
