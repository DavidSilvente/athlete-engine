package com.athleteengine.web;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

/**
 * Single-Athlete protection: one credential from configuration ({@code spring.security.user.*}),
 * form login, and remember-me so the Athlete stays signed in on their phone (ADR 0004).
 *
 * <p>For the SPA (ADR 0009): signed out, {@code /api/**} answers 401 while every other path still
 * redirects to the sign-in page, and the CSRF token travels in a cookie that the SPA sends back in
 * a header. The sign-in form and the pages' forms keep sending it as a form field.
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
        .exceptionHandling(exceptions ->
            exceptions
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), pathPattern("/api/**"))
                .defaultAuthenticationEntryPointFor(
                    new LoginUrlAuthenticationEntryPoint("/login"), AnyRequestMatcher.INSTANCE))
        .build();
  }
}
