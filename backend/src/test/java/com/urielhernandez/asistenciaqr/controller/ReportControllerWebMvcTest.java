package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportFormat;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.service.ReportService;
import com.urielhernandez.asistenciaqr.service.ReportService.ReportTicket;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Web layer tests for {@link ReportController}. */
@WebMvcTest(controllers = ReportController.class)
@Import({SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class ReportControllerWebMvcTest {

  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";

  @Autowired MockMvc mvc;
  @MockBean ReportService reportService;

  private ResultActions send(String body) throws Exception {
    return mvc.perform(
        post("/api/v1/groups/" + GID + "/reports")
            .header("X-Debug-User", TEACHER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  void createsReportWithMexicoCityRange() throws Exception {
    DateRange range =
        new DateRange(
            Instant.parse("2026-02-01T06:00:00Z"), Instant.parse("2026-03-01T05:59:59.999Z"));
    when(reportService.generate(TEACHER, GID, ReportFormat.XLSX, range))
        .thenReturn(
            new ReportTicket("http://s3/r", Instant.parse("2026-03-10T18:15:00Z"), "a.xlsx"));

    send("{\"format\":\"XLSX\",\"from\":\"2026-02-01\",\"to\":\"2026-02-28\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.url").value("http://s3/r"))
        .andExpect(jsonPath("$.expiresAt").value("2026-03-10T18:15:00Z"))
        .andExpect(jsonPath("$.fileName").value("a.xlsx"));
  }

  @Test
  void unknownFormatIsValidationError() throws Exception {
    send("{\"format\":\"DOCX\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(reportService);
  }

  @Test
  void missingFormatIsValidationError() throws Exception {
    send("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(reportService);
  }

  @Test
  void fromAfterToIsValidationError() throws Exception {
    send("{\"format\":\"PDF\",\"from\":\"2026-03-01\",\"to\":\"2026-02-01\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(reportService);
  }

  @Test
  void foreignGroupIsNotFound() throws Exception {
    when(reportService.generate(any(), any(), any(), any()))
        .thenThrow(new ResourceNotFoundException());
    send("{\"format\":\"PDF\"}").andExpect(status().isNotFound());
  }
}
