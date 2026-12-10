package com.athleteengine.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Single-Athlete protection: one credential from configuration ({@code spring.security.user.*}),
 * form login, and remember-me so the Athlete stays signed in on their phone (ADR 0004).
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
        .build();
  }
}
