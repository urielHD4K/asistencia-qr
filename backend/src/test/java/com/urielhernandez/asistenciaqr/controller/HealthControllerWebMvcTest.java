package com.urielhernandez.asistenciaqr.controller;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.service.HealthServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer tests for {@link HealthController}. */
@WebMvcTest(controllers = HealthController.class)
@Import({SecurityConfig.class, ClockConfig.class, HealthServiceImpl.class})
@ActiveProfiles("local")
class HealthControllerWebMvcTest {

  @Autowired MockMvc mvc;

  @Test
  void healthWithoutUserReturnsStatusFields() throws Exception {
    mvc.perform(get("/api/v1/public/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ok"))
        .andExpect(jsonPath("$.service").value("asistenciaqr"))
        .andExpect(jsonPath("$.version").isNotEmpty())
        .andExpect(jsonPath("$.time").value(endsWith("Z")));
  }
}
