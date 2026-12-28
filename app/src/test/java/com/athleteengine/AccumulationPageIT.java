package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.engine.Accumulation;
import jakarta.servlet.ServletContext;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.MockedStatic.Verification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.ViewResolver;

@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SessionOccurrencePageIT.AfterThursdayBoxing.class})
@Transactional
class AccumulationPageIT {

  @Autowired MockMvcTester mvc;
  @Autowired SessionOccurrencePageIT.MovableClock clock;
  @Autowired ViewResolver thymeleafViewResolver;
  @Autowired ServletContext servletContext;

  private static final String FULL_BODY = "/sessions/thu-full-body/2026-12-17";
  private static final String NOTICE = "Before this Session";

  @BeforeEach
  void afterThursdayBoxing() {
    clock.moveTo(SessionOccurrencePageIT.AfterThursdayBoxing.NOW);
  }

  @Test
  void countsBothLoggedSessionsOnTheLowerBodyAxisBeforeFullBody() {
    logHard("mon-boxing/2026-12-14");
    logHard("thu-boxing/2026-12-17");

    assertThat(body(FULL_BODY))
        .containsPattern(
            "<span>Lower body</span>\\s*</strong>\\s*"
                + "<span>2 hard Sessions logged in the 7 days before this Session\\.</span>");
  }

  @Test
  void showsNoNoticeWithFewerThanTwoHardSessions() {
    logHard("thu-boxing/2026-12-17");

    assertThat(body(FULL_BODY)).contains("Full Body").doesNotContain(NOTICE);
  }

  @Test
  void showsNoNoticeOnceTheSessionStarted() {
    logHard("mon-boxing/2026-12-14");
    logHard("thu-boxing/2026-12-17");
    assertThat(body(FULL_BODY)).contains(NOTICE);

    clock.moveTo(Instant.parse("2026-12-17T16:00:00Z"));

    assertThat(body(FULL_BODY)).contains("name=\"effort\"").doesNotContain(NOTICE);
  }

  @Test
  void writesSucceedWithoutComputingTheEvidence() {
    Matcher exercise =
        Pattern.compile("name=\"exercise\" value=\"([^\"]+)\"").matcher(body(FULL_BODY));
    assertThat(exercise.find()).isTrue();
    Verification evidence = () -> Accumulation.before(any(), any(), any(), any(), any(), anyInt());

    try (MockedStatic<Accumulation> accumulation =
        mockStatic(
            Accumulation.class,
            invocation -> {
              if (invocation.getMethod().getName().equals("before")) {
                throw new IllegalStateException("evidence unavailable");
              }
              return invocation.callRealMethod();
            })) {
      assertThat(post(FULL_BODY + "/remove-set").param("exercise", exercise.group(1)))
          .hasRedirectedUrl(FULL_BODY);
      logHard("thu-boxing/2026-12-17");
      assertThat(post("/sessions/sat-upper/2026-12-19/skip"))
          .hasRedirectedUrl("/sessions/sat-upper/2026-12-19");
      accumulation.verify(evidence, never());

      assertThat(mvc.get().uri(FULL_BODY).with(user("athlete"))).hasFailed();
      accumulation.verify(evidence);
    }
  }

  @Test
  void labelsAnAxisItHasNoWordingForWithItsName() throws Exception {
    Supplier<List<Signal>> signals = () -> List.of(new Signal(TimeUnit.DAYS, 2, 0));
    MockHttpServletResponse response = new MockHttpServletResponse();

    thymeleafViewResolver
        .resolveViewName("accumulation", Locale.ENGLISH)
        .render(
            Map.of("canSkip", true, "canLog", false, "accumulation", signals),
            new MockHttpServletRequest(servletContext),
            response);

    assertThat(response.getContentAsString())
        .containsPattern("<strong>\\s*<span>DAYS</span>\\s*</strong>");
  }

  public record Signal(TimeUnit axis, int recent, int previous) {
    public boolean sustained() {
      return false;
    }
  }

  private void logHard(String occurrence) {
    assertThat(
            post("/sessions/" + occurrence + "/log")
                .param("minutes", "60")
                .param("effort", "7")
                .param("sessionType", "Conditioning"))
        .hasStatus3xxRedirection();
  }

  private MockMvcRequestBuilder post(String uri) {
    return mvc.post().uri(uri).with(user("athlete")).with(csrf());
  }

  private String body(String uri) {
    MvcTestResult result = mvc.get().uri(uri).with(user("athlete")).exchange();
    assertThat(result).hasStatusOk();
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }
}
