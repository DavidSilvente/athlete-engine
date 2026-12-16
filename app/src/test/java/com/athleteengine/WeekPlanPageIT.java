package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The read-only page of this week's Plan, over the founder's seeded data. */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, WeekPlanPageIT.Wednesday.class})
class WeekPlanPageIT {

  @Autowired MockMvcTester mvc;

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri("/plan").accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void showsEachDayOfThisWeek() {
    assertThat(mvc.get().uri("/plan").with(user("athlete")))
        .hasStatusOk()
        .bodyText()
        .contains("Mon 14 Dec", "Wed 16 Dec", "Sun 20 Dec")
        .doesNotContain("Mon 21 Dec", "Sun 13 Dec");
  }

  @Test
  void showsFixedBoxingWithItsTimeAndDuration() {
    assertThat(mvc.get().uri("/plan").with(user("athlete")))
        .bodyText()
        .containsPattern("(?s)Thu 17 Dec.*09:00.*Boxing.*Fixed.*60 min.*17:00.*Gym · Full Body");
  }

  @Test
  void showsThePrescriptionOfEachGymSession() {
    assertThat(mvc.get().uri("/plan").with(user("athlete")))
        .bodyText()
        .containsPattern("(?s)Gym · Full Body.*75 min.*Back squat.*4 × 80% 1RM")
        .containsPattern("(?s)Romanian deadlift.*3 × RIR 2")
        .contains("Gym · Upper (aesthetic)", "Gym · Upper", "Gym · Lower", "Standing calf raise");
  }

  /** Wednesday 16 December 2026, midday in Madrid. */
  @TestConfiguration(proxyBeanMethods = false)
  static class Wednesday {
    @Bean
    @Primary
    Clock wednesday() {
      return Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("Europe/Madrid"));
    }
  }
}
