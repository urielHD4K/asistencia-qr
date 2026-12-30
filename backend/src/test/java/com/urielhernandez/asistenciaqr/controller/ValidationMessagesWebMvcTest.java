package com.urielhernandez.asistenciaqr.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.mapper.GroupMapperImpl;
import com.urielhernandez.asistenciaqr.service.DashboardService;
import com.urielhernandez.asistenciaqr.service.GroupService;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Los mensajes de validación salen en español aunque la petición pida inglés. */
@WebMvcTest(controllers = GroupController.class)
@Import({GroupMapperImpl.class, SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class ValidationMessagesWebMvcTest {

  @Autowired MockMvc mvc;
  @MockBean GroupService groupService;
  @MockBean DashboardService dashboardService;

  @Test
  void sizeAndNotBlankMessagesAreInSpanishForEnglishLocale() throws Exception {
    mvc.perform(
            post("/api/v1/groups")
                .header("X-Debug-User", "teacher-1")
                .locale(Locale.US)
                .header("Accept-Language", "en-US")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"ab\",\"subject\":\"  \",\"period\":\"2026-1\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.fieldErrors[*].message")
                .value(hasItem("Debe tener entre 3 y 80 caracteres")))
        .andExpect(jsonPath("$.fieldErrors[*].message").value(hasItem("No debe estar vacío")));
  }
}
