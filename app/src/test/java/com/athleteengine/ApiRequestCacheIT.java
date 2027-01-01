package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Where signing in lands: the page asked for while signed out, never a JSON URL under /api. */
@SpringBootTest(properties = {"APP_USERNAME=athlete", "APP_REMEMBER_ME_KEY=${random.uuid}"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiRequestCacheIT {

  private static final String PASSWORD = UUID.randomUUID().toString();

  @DynamicPropertySource
  static void credential(DynamicPropertyRegistry registry) {
    registry.add("APP_PASSWORD", () -> PASSWORD);
  }

  @Autowired MockMvcTester mvc;

  @Test
  void signingInNeverLandsOnAnApiUrl() {
    MockHttpSession session = new MockHttpSession();
    assertThat(mvc.get().uri("/api/home").session(session)).hasStatus(HttpStatus.UNAUTHORIZED);

    assertThat(signIn(session)).hasRedirectedUrl("/");
  }

  @Test
  void anApiRequestKeepsThePageAskedForBeforeIt() {
    MockHttpSession session = new MockHttpSession();
    assertThat(mvc.get().uri("/app/plan").session(session)).hasRedirectedUrl("/login");
    assertThat(mvc.get().uri("/api/home").session(session)).hasStatus(HttpStatus.UNAUTHORIZED);

    assertThat(signIn(session)).hasRedirectedUrl("http://localhost/app/plan?continue");
  }

  @Test
  void aBackgroundRequestStillKeepsThePageAskedForBeforeIt() {
    MockHttpSession session = new MockHttpSession();
    assertThat(mvc.get().uri("/app/plan").session(session)).hasRedirectedUrl("/login");
    assertThat(
            mvc.get()
                .uri("/app/stats")
                .header("X-Requested-With", "XMLHttpRequest")
                .session(session))
        .hasRedirectedUrl("/login");

    assertThat(signIn(session)).hasRedirectedUrl("http://localhost/app/plan?continue");
  }

  private MvcTestResult signIn(MockHttpSession session) {
    return mvc.post()
        .uri("/login")
        .session(session)
        .with(csrf())
        .param("username", "athlete")
        .param("password", PASSWORD)
        .exchange();
  }
}
