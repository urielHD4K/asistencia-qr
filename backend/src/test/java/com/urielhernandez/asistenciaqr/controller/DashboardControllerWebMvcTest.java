package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.mapper.DashboardMapperImpl;
import com.urielhernandez.asistenciaqr.service.DashboardService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer tests for {@link DashboardController}. */
@WebMvcTest(controllers = DashboardController.class)
@Import({DashboardMapperImpl.class, SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class DashboardControllerWebMvcTest {

  private static final String USER = "X-Debug-User";
  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final String URL = "/api/v1/groups/" + GID + "/dashboard";

  @Autowired MockMvc mvc;

  @MockBean DashboardService dashboardService;

  @Test
  void returnsTotalsAndInterpretsDatesInMexicoCity() throws Exception {
    StudentAttendance ana =
        new StudentAttendance(
            "A001", "Ana", null, 1, 1, 0, 0, 2, 100.0, Map.of("s1", AttendanceStatus.PRESENT));
    DateRange range =
        new DateRange(
            Instant.parse("2026-02-01T06:00:00Z"), Instant.parse("2026-03-01T05:59:59.999Z"));
    when(dashboardService.summary(TEACHER, GID, range))
        .thenReturn(new AttendanceSummary(range, List.of(), List.of(ana), 100.0));

    mvc.perform(
            get(URL).header(USER, TEACHER).param("from", "2026-02-01").param("to", "2026-02-28"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.groupPercentage").value(100.0))
        .andExpect(jsonPath("$.closedSessions").value(0))
        .andExpect(jsonPath("$.students[0].matricula").value("A001"))
        .andExpect(jsonPath("$.students[0].late").value(1))
        .andExpect(jsonPath("$.students[0].sessions").value(2))
        .andExpect(jsonPath("$.students[0].percentage").value(100.0));
  }

  @Test
  void withoutSessionsPercentagesAreNull() throws Exception {
    StudentAttendance ana =
        new StudentAttendance("A001", "Ana", null, 0, 0, 0, 0, 0, null, Map.of());
    when(dashboardService.summary(TEACHER, GID, DateRange.unbounded()))
        .thenReturn(new AttendanceSummary(DateRange.unbounded(), List.of(), List.of(ana), null));

    mvc.perform(get(URL).header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.groupPercentage").isEmpty())
        .andExpect(jsonPath("$.students[0].percentage").isEmpty());
    verify(dashboardService).summary(TEACHER, GID, DateRange.unbounded());
  }

  @Test
  void fromAfterToReturns400() throws Exception {
    mvc.perform(
            get(URL).header(USER, TEACHER).param("from", "2026-03-02").param("to", "2026-03-01"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(dashboardService);
  }

  @Test
  void malformedDateReturns400() throws Exception {
    mvc.perform(get(URL).header(USER, TEACHER).param("from", "01/02/2026"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
  }

  @Test
  void foreignGroupReturns404() throws Exception {
    when(dashboardService.summary(eq(TEACHER), eq(GID), any()))
        .thenThrow(new ResourceNotFoundException("El grupo no existe"));

    mvc.perform(get(URL).header(USER, TEACHER))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }
}
