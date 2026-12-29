package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import jakarta.servlet.http.Cookie;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * How the JSON API under {@code /api} is protected (ADR 0009), and that the sign-in form keeps
 * working with the CSRF token kept in a cookie. No endpoint is mapped under {@code /api} yet, so a
 * request that gets through security ends in 404.
 */
@SpringBootTest(properties = {"APP_USERNAME=athlete", "APP_REMEMBER_ME_KEY=${random.uuid}"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiSecurityIT {

  private static final Pattern CSRF_FIELD =
      Pattern.compile(
          "name=\"_csrf\"[^>]*value=\"([^\"]+)\"|value=\"([^\"]+)\"[^>]*name=\"_csrf\"");

  // The sign-in test needs the credential, so it is generated here rather than in a literal.
  private static final String PASSWORD = UUID.randomUUID().toString();

  @DynamicPropertySource
  static void credential(DynamicPropertyRegistry registry) {
    registry.add("APP_PASSWORD", () -> PASSWORD);
  }

  @Autowired MockMvcTester mvc;

  @Test
  void signedOutTheApiAnswers401InsteadOfRedirecting() {
    assertThat(mvc.get().uri("/api/anything").accept(MediaType.APPLICATION_JSON))
        .hasStatus(HttpStatus.UNAUTHORIZED)
        .doesNotContainHeader("Location");
  }

  @Test
  void signedOutAPageStillRedirectsToSignInWhateverItAccepts() {
    assertThat(mvc.get().uri("/").accept(MediaType.APPLICATION_JSON))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void theCsrfTokenIsSentInACookieTheSpaCanRead() {
    Cookie token = xsrfCookie(mvc.get().uri("/api/anything").with(user("athlete")).exchange());

    assertThat(token.getValue()).isNotBlank();
    assertThat(token.isHttpOnly()).isFalse();
  }

  @Test
  void aWriteWithoutTheTokenIsForbidden() {
    assertThat(mvc.post().uri("/api/anything").with(user("athlete")))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void aWriteEchoingTheCookieInTheHeaderGetsThroughSecurity() {
    Cookie token = xsrfCookie(mvc.get().uri("/api/anything").with(user("athlete")).exchange());

    assertThat(
            mvc.post()
                .uri("/api/anything")
                .with(user("athlete"))
                .cookie(token)
                .header("X-XSRF-TOKEN", token.getValue()))
        .hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void theSignInFormWorksWithTheTokenItRenders() throws UnsupportedEncodingException {
    MvcTestResult page = mvc.get().uri("/login").exchange();
    String body = page.getResponse().getContentAsString(StandardCharsets.UTF_8);
    Matcher field = CSRF_FIELD.matcher(body);
    assertThat(field.find()).as("the sign-in page renders a _csrf field").isTrue();
    String csrf = field.group(1) != null ? field.group(1) : field.group(2);

    var signIn =
        mvc.post()
            .uri("/login")
            .session((MockHttpSession) page.getRequest().getSession())
            .param("_csrf", csrf)
            .param("username", "athlete")
            .param("password", PASSWORD);
    Cookie[] cookies = page.getResponse().getCookies();
    if (cookies.length > 0) {
      signIn.cookie(cookies);
    }

    assertThat(signIn).hasRedirectedUrl("/");
  }

  private static Cookie xsrfCookie(MvcTestResult result) {
    Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
    assertThat(cookie).as("XSRF-TOKEN cookie").isNotNull();
    return cookie;
  }
}
