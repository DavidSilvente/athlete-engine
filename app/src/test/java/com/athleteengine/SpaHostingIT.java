package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The SPA built from {@code frontend/} is packaged into the jar and served under /app/. */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SpaHostingIT {

  private static final Pattern SCRIPT = Pattern.compile("src=\"(/app/assets/[^\"]+\\.js)\"");

  @Autowired MockMvcTester mvc;

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri("/app/").accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void servesTheSpaShell() throws UnsupportedEncodingException {
    assertThat(shell("/app/"))
        .contains("<div id=\"root\"></div>", "rel=\"manifest\" href=\"/manifest.webmanifest\"");
  }

  @Test
  void aDeepLinkGetsTheSameShellSoTheSpaCanRouteIt() throws UnsupportedEncodingException {
    assertThat(shell("/app/sessions/thu-full-body/2026-12-17")).isEqualTo(shell("/app/"));
  }

  @Test
  void servesTheScriptTheShellLoads() throws UnsupportedEncodingException {
    Matcher script = SCRIPT.matcher(shell("/app/"));
    assertThat(script.find()).as("the shell loads a script from /app/assets/").isTrue();

    assertThat(mvc.get().uri(script.group(1)).with(user("athlete")))
        .hasStatusOk()
        .contentType()
        .isCompatibleWith("text/javascript");
  }

  @Test
  void aMissingAssetIsNotFoundRatherThanTheShell() {
    assertThat(mvc.get().uri("/app/assets/missing.js").with(user("athlete")))
        .hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void theBarePathRedirectsToTheTrailingSlash() {
    assertThat(mvc.get().uri("/app").with(user("athlete"))).hasRedirectedUrl("/app/");
  }

  private String shell(String path) throws UnsupportedEncodingException {
    var result = mvc.get().uri(path).with(user("athlete")).accept(MediaType.TEXT_HTML).exchange();
    // MockMvc records a forward instead of following it; the servlet container follows it.
    String forward = result.getResponse().getForwardedUrl();
    if (forward != null) {
      result = mvc.get().uri(forward).with(user("athlete")).accept(MediaType.TEXT_HTML).exchange();
    }
    assertThat(result).hasStatusOk().contentType().isCompatibleWith(MediaType.TEXT_HTML);
    return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
  }
}
