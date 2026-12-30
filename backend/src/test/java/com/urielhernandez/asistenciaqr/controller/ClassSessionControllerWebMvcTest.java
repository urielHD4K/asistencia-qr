package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Page;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.service.ClassSessionService;
import com.urielhernandez.asistenciaqr.service.QrTicket;
import com.urielhernandez.asistenciaqr.service.StartSessionCommand;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer tests for {@link ClassSessionController}. */
@WebMvcTest(controllers = ClassSessionController.class)
@Import({SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class ClassSessionControllerWebMvcTest {

  private static final String USER = "X-Debug-User";
  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final String SID = "01JABCDEFGHJKMNPQRSTVWXYZ1";
  private static final String BASE = "/api/v1/groups/" + GID + "/sessions";

  @Autowired MockMvc mvc;
  @MockBean ClassSessionService sessionService;

  private static ClassSession open(int d, int t) {
    return new ClassSession(
        SID, GID, "Grupo", Instant.now().truncatedTo(ChronoUnit.SECONDS), d, t, null, 0);
  }

  private static ClassSession closed() {
    Instant start = Instant.parse("2026-01-10T10:00:00Z");
    return new ClassSession(SID, GID, "Grupo", start, 5, 3, start.plusSeconds(60), 2);
  }

  @Test
  void startWithoutBodyUsesDefaults() throws Exception {
    when(sessionService.start(TEACHER, GID, new StartSessionCommand(null, null)))
        .thenReturn(open(5, 3));
    mvc.perform(post(BASE).header(USER, TEACHER))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", BASE + "/" + SID))
        .andExpect(jsonPath("$.id").value(SID))
        .andExpect(jsonPath("$.durationMinutes").value(5))
        .andExpect(jsonPath("$.lateThresholdMinutes").value(3))
        .andExpect(jsonPath("$.status").value("OPEN"));
  }

  @Test
  void startWithValuesReturns201() throws Exception {
    when(sessionService.start(TEACHER, GID, new StartSessionCommand(10, 4)))
        .thenReturn(open(10, 4));
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"durationMinutes\":10,\"lateThresholdMinutes\":4}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.durationMinutes").value(10))
        .andExpect(jsonPath("$.endsAt").exists());
  }

  @Test
  void startWithDurationOutOfRangeReturns400() throws Exception {
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"durationMinutes\":31,\"lateThresholdMinutes\":3}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(sessionService);
  }

  @Test
  void startWithThresholdNotBelowDurationReturns400() throws Exception {
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"durationMinutes\":5,\"lateThresholdMinutes\":5}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(sessionService);
  }

  @Test
  void startWithOpenSessionReturns409() throws Exception {
    when(sessionService.start(any(), any(), any()))
        .thenThrow(new ConflictException("Ya hay una sesión abierta"));
    mvc.perform(post(BASE).header(USER, TEACHER))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));
  }

  @Test
  void startInForeignGroupReturns404() throws Exception {
    when(sessionService.start(any(), any(), any()))
        .thenThrow(new ResourceNotFoundException("Grupo no encontrado"));
    mvc.perform(post(BASE).header(USER, TEACHER))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void historyPassesCursorAndReturnsPage() throws Exception {
    when(sessionService.history(TEACHER, GID, "abc"))
        .thenReturn(new Page<>(List.of(closed()), "next"));
    mvc.perform(get(BASE).param("cursor", "abc").header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].id").value(SID))
        .andExpect(jsonPath("$.items[0].status").value("CLOSED"))
        .andExpect(jsonPath("$.items[0].blockedAttempts").value(2))
        .andExpect(jsonPath("$.items[0].closedAt").exists())
        .andExpect(jsonPath("$.nextCursor").value("next"));
  }

  @Test
  void closeReturns200() throws Exception {
    when(sessionService.close(TEACHER, GID, SID)).thenReturn(closed());
    mvc.perform(post(BASE + "/" + SID + "/close").header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"));
  }

  @Test
  void closeAlreadyClosedReturns409() throws Exception {
    when(sessionService.close(TEACHER, GID, SID))
        .thenThrow(new ConflictException("La sesión ya está cerrada"));
    mvc.perform(post(BASE + "/" + SID + "/close").header(USER, TEACHER))
        .andExpect(status().isConflict());
  }

  @Test
  void qrReturns200() throws Exception {
    Instant exp = Instant.parse("2026-01-10T10:00:30Z");
    when(sessionService.issueQr(TEACHER, GID, SID))
        .thenReturn(new QrTicket("tok.sig", "http://x/r?t=tok.sig", "iVBOR", exp, exp, 7, 1));
    mvc.perform(get(BASE + "/" + SID + "/qr").header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.token").value("tok.sig"))
        .andExpect(jsonPath("$.attendeeCount").value(7))
        .andExpect(jsonPath("$.blockedAttempts").value(1));
  }

  @Test
  void qrOfClosedSessionReturns409() throws Exception {
    when(sessionService.issueQr(TEACHER, GID, SID))
        .thenThrow(new ConflictException("La sesión está cerrada"));
    mvc.perform(get(BASE + "/" + SID + "/qr").header(USER, TEACHER))
        .andExpect(status().isConflict());
  }

  @Test
  void invalidSessionIdReturns400() throws Exception {
    mvc.perform(get(BASE + "/bad/qr").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(sessionService);
  }

  @Test
  void missingTeacherReturns401() throws Exception {
    mvc.perform(post(BASE))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    verifyNoInteractions(sessionService);
  }
}
