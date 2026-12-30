package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.service.AttendanceService;
import com.urielhernandez.asistenciaqr.service.PublicSessionInfo;
import com.urielhernandez.asistenciaqr.service.RegistrationResult;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Web layer tests for {@link PublicAttendanceController}; no teacher header is ever sent. */
@WebMvcTest(controllers = PublicAttendanceController.class)
@Import({SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class PublicAttendanceControllerWebMvcTest {

  private static final String DEVICE = "3f2b8c1e-9a4d-4e7f-8b2c-1d2e3f4a5b6c";
  private static final Instant AT = Instant.parse("2026-01-10T10:01:00Z");

  @Autowired MockMvc mvc;
  @MockBean AttendanceService attendanceService;

  private static MockHttpServletRequestBuilder register(String body) {
    return post("/api/v1/public/attendance")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .with(
            r -> {
              r.setRemoteAddr("203.0.113.7");
              return r;
            });
  }

  private static String body(String matricula, String device) {
    return "{\"token\":\"abc.def\",\"matricula\":\""
        + matricula
        + "\",\"deviceId\":\""
        + device
        + "\"}";
  }

  @Test
  void sessionInfoWithoutAuthReturns200() throws Exception {
    when(attendanceService.publicSessionInfo("abc.def"))
        .thenReturn(new PublicSessionInfo("Redes 1", AT));
    mvc.perform(get("/api/v1/public/sessions").param("token", "abc.def"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.groupName").value("Redes 1"))
        .andExpect(jsonPath("$.endsAt").value("2026-01-10T10:01:00Z"));
  }

  @Test
  void sessionInfoExpiredReturns410() throws Exception {
    when(attendanceService.publicSessionInfo(anyString())).thenThrow(new QrTokenExpiredException());
    mvc.perform(get("/api/v1/public/sessions").param("token", "abc.def"))
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("QR_EXPIRED"));
  }

  @Test
  void registerReturns201WithSpanishLabelAndRemoteIp() throws Exception {
    AttendanceRecord rec =
        new AttendanceRecord("s", "g", "A1234", AT, AttendanceStatus.LATE, AT, false, null);
    when(attendanceService.register("abc.def", "a1234", UUID.fromString(DEVICE), "203.0.113.7"))
        .thenReturn(new RegistrationResult(rec, "Ana"));
    mvc.perform(register(body("a1234", DEVICE)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.studentName").value("Ana"))
        .andExpect(jsonPath("$.matricula").value("A1234"))
        .andExpect(jsonPath("$.status").value("RETARDO"))
        .andExpect(jsonPath("$.recordedAt").value("2026-01-10T10:01:00Z"));
  }

  @Test
  void invalidDeviceIdReturns400() throws Exception {
    mvc.perform(register(body("A1234", "not-a-uuid")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(attendanceService);
  }

  @Test
  void missingFieldsReturn400() throws Exception {
    mvc.perform(register("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    mvc.perform(register(body("A!", DEVICE))).andExpect(status().isBadRequest());
    verifyNoInteractions(attendanceService);
  }

  @Test
  void tooLongTokenReturns400() throws Exception {
    String token = "a".repeat(513);
    mvc.perform(
            register(
                "{\"token\":\""
                    + token
                    + "\",\"matricula\":\"A1234\",\"deviceId\":\""
                    + DEVICE
                    + "\"}"))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(attendanceService);
  }

  @Test
  void serviceErrorsMapToStatusCodes() throws Exception {
    when(attendanceService.register(anyString(), anyString(), any(), anyString()))
        .thenThrow(new ResourceNotFoundException())
        .thenThrow(new ConflictException())
        .thenThrow(new DeviceAlreadyUsedException())
        .thenThrow(new QrTokenExpiredException())
        .thenThrow(new RateLimitExceededException());
    mvc.perform(register(body("A1234", DEVICE)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    mvc.perform(register(body("A1234", DEVICE)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));
    mvc.perform(register(body("A1234", DEVICE)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DEVICE_ALREADY_USED"));
    mvc.perform(register(body("A1234", DEVICE)))
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("QR_EXPIRED"));
    mvc.perform(register(body("A1234", DEVICE)))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
  }
}
