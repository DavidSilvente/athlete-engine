package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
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

  /** The key of the one proposal labelled {@code label} that changes {@code occurrence}. */
  Object key(String occurrence, String label) {
    List<Object> keys =
        JsonPath.read(get(occurrence), "$.adjustments.forThis[?(@.label == '" + label + "')].key");
    assertThat(keys).hasSize(1);
    return keys.getFirst();
  }

  MvcTestResult accept(String occurrence, Object key) {
    return post(occurrence + "/adjustments/accept", Map.of("key", key));
  }

  void accept(String occurrence, String label) {
    assertThat(accept(occurrence, key(occurrence, label))).hasStatusOk();
  }

  static String text(MvcTestResult result) {
    return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
  }
}
