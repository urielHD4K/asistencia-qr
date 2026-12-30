package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.service.AttendanceService;
import com.urielhernandez.asistenciaqr.service.SessionAttendance;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Web layer tests for {@link AttendanceController}. */
@WebMvcTest(controllers = AttendanceController.class)
@Import({SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class AttendanceControllerWebMvcTest {

  private static final String USER = "X-Debug-User";
  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final String SID = "01JABCDEFGHJKMNPQRSTVWXYZ1";
  private static final String BASE = "/api/v1/groups/" + GID + "/sessions/" + SID + "/attendance";
  private static final Instant START = Instant.parse("2026-01-10T10:00:00Z");

  @Autowired MockMvc mvc;
  @MockBean AttendanceService attendanceService;

  private static MockHttpServletRequestBuilder correct(String status) {
    return put(BASE + "/A1234")
        .header(USER, TEACHER)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"" + status + "\"}");
  }

  private static AttendanceRecord record(AttendanceStatus s) {
    return new AttendanceRecord(SID, GID, "A1234", START, s, START, true, START);
  }

  @Test
  void listReturnsEntriesWithDerivedAbsencesAndBlockedAttempts() throws Exception {
    ClassSession closed = new ClassSession(SID, GID, "G", START, 5, 3, START.plusSeconds(60), 2);
    when(attendanceService.listBySession(TEACHER, GID, SID))
        .thenReturn(
            new SessionAttendance(
                closed,
                List.of(
                    new SessionAttendanceEntry(
                        "A1234", "Ana", AttendanceStatus.PRESENT, START, false),
                    new SessionAttendanceEntry(
                        "B5678", "Beto", AttendanceStatus.ABSENT, null, false)),
                2));
    mvc.perform(get(BASE).header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessionStatus").value("CLOSED"))
        .andExpect(jsonPath("$.blockedAttempts").value(2))
        .andExpect(jsonPath("$.entries[0].status").value("PRESENTE"))
        .andExpect(jsonPath("$.entries[1].status").value("AUSENTE"))
        .andExpect(jsonPath("$.entries[1].name").value("Beto"));
  }

  @Test
  void listOfOpenSessionShowsPendingAsNull() throws Exception {
    ClassSession open = new ClassSession(SID, GID, "G", Instant.now(), 30, 3, null, 0);
    when(attendanceService.listBySession(TEACHER, GID, SID))
        .thenReturn(
            new SessionAttendance(
                open, List.of(new SessionAttendanceEntry("A1234", "Ana", null, null, false)), 0));
    mvc.perform(get(BASE).header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessionStatus").value("OPEN"))
        .andExpect(jsonPath("$.entries[0].status").doesNotExist());
  }

  @Test
  void listWithoutTeacherReturns401() throws Exception {
    mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
    verifyNoInteractions(attendanceService);
  }

  @Test
  void listOfForeignGroupReturns404() throws Exception {
    when(attendanceService.listBySession(anyString(), anyString(), anyString()))
        .thenThrow(new ResourceNotFoundException());
    mvc.perform(get(BASE).header(USER, TEACHER))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void correctAcceptsSpanishLabel() throws Exception {
    when(attendanceService.correct(TEACHER, GID, SID, "A1234", AttendanceStatus.EXCUSED))
        .thenReturn(record(AttendanceStatus.EXCUSED));
    mvc.perform(correct("JUSTIFICADO"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("JUSTIFICADO"))
        .andExpect(jsonPath("$.manual").value(true));
  }

  @Test
  void correctAcceptsEnumName() throws Exception {
    when(attendanceService.correct(TEACHER, GID, SID, "A1234", AttendanceStatus.LATE))
        .thenReturn(record(AttendanceStatus.LATE));
    mvc.perform(correct("late"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("RETARDO"));
  }

  @Test
  void correctWithUnknownStatusReturns400() throws Exception {
    mvc.perform(correct("TARDE"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(attendanceService);
  }

  @Test
  void correctOfUnknownStudentReturns404() throws Exception {
    when(attendanceService.correct(
            anyString(), anyString(), anyString(), anyString(), eq(AttendanceStatus.ABSENT)))
        .thenThrow(new ResourceNotFoundException());
    mvc.perform(correct("AUSENTE")).andExpect(status().isNotFound());
  }

  @Test
  void correctWithInvalidMatriculaReturns400() throws Exception {
    mvc.perform(
            put(BASE + "/a-b")
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PRESENTE\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(attendanceService);
  }

  @Test
  void correctWithBadSessionIdReturns400() throws Exception {
    mvc.perform(
            put("/api/v1/groups/" + GID + "/sessions/bad/attendance/A1234")
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PRESENTE\"}"))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(attendanceService);
  }
}
