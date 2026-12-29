package com.athleteengine.web;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Single-Athlete protection: one credential from configuration ({@code spring.security.user.*}),
 * form login, and remember-me so the Athlete stays signed in on their phone (ADR 0004).
 *
 * <p>For the SPA (ADR 0009): signed out, {@code /api/**} answers 401 while every other path still
 * redirects to the sign-in page, and the CSRF token travels in a cookie that the SPA sends back in
 * a header. The sign-in form and the pages' forms keep sending it as a form field. An {@code
 * /api/**} request is never saved as the page to return to after signing in.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, @Value("${athlete-engine.remember-me-key}") String rememberMeKey) {
    return http.authorizeHttpRequests(requests ->
            requests
                .requestMatchers(
                    "/manifest.webmanifest", "/icons/**", "/webjars/**", "/actuator/health")
                .permitAll()
                .anyRequest()
                .authenticated())
        .formLogin(form -> form.permitAll())
        .rememberMe(rememberMe -> rememberMe.key(rememberMeKey))
        .csrf(csrf -> csrf.spa())
        .with(new NeverReturnToTheApi(), Customizer.withDefaults())
        .exceptionHandling(exceptions ->
            exceptions
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), pathPattern("/api/**"))
                .defaultAuthenticationEntryPointFor(
                    new LoginUrlAuthenticationEntryPoint("/login"), AnyRequestMatcher.INSTANCE))
        .build();
  }

  /**
   * Wraps Spring Security's own request cache rather than replacing it: a replacement would lose
   * its default exclusions (favicon, XHR, JSON, writes), which it does not expose.
   */
  private static final class NeverReturnToTheApi
      extends AbstractHttpConfigurer<NeverReturnToTheApi, HttpSecurity> {

    @Override
    public void init(HttpSecurity http) {
      http.setSharedObject(
          RequestCache.class,
          excluding(pathPattern("/api/**"), http.getSharedObject(RequestCache.class)));
    }

    private static RequestCache excluding(RequestMatcher excluded, RequestCache cache) {
      return new RequestCache() {
        @Override
        public void saveRequest(HttpServletRequest request, HttpServletResponse response) {
          if (!excluded.matches(request)) {
            cache.saveRequest(request, response);
          }
        }

        @Override
        public SavedRequest getRequest(HttpServletRequest request, HttpServletResponse response) {
          return cache.getRequest(request, response);
        }

        @Override
        public HttpServletRequest getMatchingRequest(
            HttpServletRequest request, HttpServletResponse response) {
          return cache.getMatchingRequest(request, response);
        }

        @Override
        public void removeRequest(HttpServletRequest request, HttpServletResponse response) {
          cache.removeRequest(request, response);
        }
      };
    }
  }
}
