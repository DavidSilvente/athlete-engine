package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;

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

  @Test
  void showsLowerBodyEvidenceBeforeFullBodyEvenWithOtherSessionsUnlogged() {
    clock.moveTo(SessionOccurrencePageIT.AfterThursdayBoxing.NOW);
    for (String occurrence : List.of("mon-boxing/2026-12-14", "thu-boxing/2026-12-17")) {
      assertThat(
              mvc.post()
                  .uri("/sessions/" + occurrence + "/log")
                  .with(user("athlete"))
                  .with(csrf())
                  .param("minutes", "60")
                  .param("effort", "7")
                  .param("sessionType", "Conditioning"))
          .hasStatus3xxRedirection();
    }

    assertThat(mvc.get().uri("/sessions/thu-full-body/2026-12-17").with(user("athlete")))
        .hasStatusOk()
        .bodyText()
        .contains("Lower body", "2 hard Sessions logged in the 7 days before this Session.");
  }
}
