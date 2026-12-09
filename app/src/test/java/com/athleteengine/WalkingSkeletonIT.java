package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest(
    properties = {"APP_USERNAME=athlete", "APP_PASSWORD=s3cret", "APP_REMEMBER_ME_KEY=test-key"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WalkingSkeletonIT {

  @Autowired MockMvcTester mvc;
  @Autowired Flyway flyway;

  @Test
  void baselineMigrationIsApplied() {
    assertThat(flyway.info().applied())
        .anySatisfy(m -> assertThat(m.getVersion().getVersion()).isEqualTo("1"));
  }

  @Test
  void homePageRequiresLogin() {
    assertThat(mvc.get().uri("/").accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void configuredCredentialSignsInAndIsRemembered() {
    assertThat(
            mvc.post()
                .uri("/login")
                .with(csrf())
                .param("username", "athlete")
                .param("password", "s3cret")
                .param("remember-me", "on"))
        .hasRedirectedUrl("/")
        .cookies()
        .containsCookie("remember-me");
  }

  @Test
  void wrongPasswordIsRejected() {
    assertThat(
            mvc.post()
                .uri("/login")
                .with(csrf())
                .param("username", "athlete")
                .param("password", "wrong"))
        .hasRedirectedUrl("/login?error");
  }

  @Test
  void homePageLoadsHtmx() {
    assertThat(mvc.get().uri("/").with(user("athlete")))
        .hasStatusOk()
        .bodyText()
        .contains("Athlete Engine")
        .contains("hx-get=\"/status\"")
        .containsPattern("<script src=\"/webjars/htmx\\.org/[^\"]+/htmx\\.min\\.js\"");
  }

  @Test
  void htmxAssetIsServed() {
    assertThat(mvc.get().uri("/webjars/htmx.org/dist/htmx.min.js")).hasStatusOk();
  }

  @Test
  void statusIsAnHtmxFragment() {
    assertThat(mvc.get().uri("/status").header("HX-Request", "true").with(user("athlete")))
        .hasStatusOk()
        .bodyText()
        .contains("Engine ready")
        .doesNotContain("<html");
  }

  @Test
  void pwaManifestIsPublic() {
    assertThat(mvc.get().uri("/manifest.webmanifest"))
        .hasStatusOk()
        .hasContentType("application/manifest+json")
        .bodyJson()
        .extractingPath("$.name")
        .isEqualTo("Athlete Engine");
  }

  @Test
  void manifestIconIsPublic() {
    assertThat(mvc.get().uri("/icons/icon.svg")).hasStatusOk();
  }

  @Test
  void healthIsPublicAndUp() {
    assertThat(mvc.get().uri("/actuator/health"))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.status")
        .isEqualTo("UP");
  }
}
