package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.exception.InvalidCsvException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.service.CsvImportService;
import com.urielhernandez.asistenciaqr.service.CsvImportService.CsvImportResult;
import com.urielhernandez.asistenciaqr.service.CsvImportService.RejectedRow;
import com.urielhernandez.asistenciaqr.service.CsvImportService.UploadTicket;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer tests for {@link CsvImportController}. */
@WebMvcTest(controllers = CsvImportController.class)
@Import({SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class CsvImportControllerWebMvcTest {

  private static final String USER = "X-Debug-User";
  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final String UID = "01JABCDEFGHJKMNPQRSTVWXYZ1";
  private static final String BASE = "/api/v1/groups/" + GID + "/imports";

  @Autowired MockMvc mvc;

  @MockBean CsvImportService csvImportService;

  @Test
  void requestUploadReturns201() throws Exception {
    when(csvImportService.requestUpload(TEACHER, GID))
        .thenReturn(new UploadTicket(UID, "http://s3/put", Instant.parse("2026-01-10T10:05:00Z")));
    mvc.perform(post(BASE).header(USER, TEACHER))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.uploadId").value(UID))
        .andExpect(jsonPath("$.uploadUrl").value("http://s3/put"))
        .andExpect(jsonPath("$.expiresAt").value("2026-01-10T10:05:00Z"))
        .andExpect(jsonPath("$.maxBytes").value(1048576));
  }

  @Test
  void processReturns200() throws Exception {
    when(csvImportService.process(TEACHER, GID, UID))
        .thenReturn(new CsvImportResult(2, 1, List.of(new RejectedRow(4, "Matrícula inválida"))));
    mvc.perform(post(BASE + "/" + UID + "/process").header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enrolled").value(2))
        .andExpect(jsonPath("$.rejected").value(1))
        .andExpect(jsonPath("$.rejectedRows[0].line").value(4))
        .andExpect(jsonPath("$.rejectedRows[0].reason").value("Matrícula inválida"));
  }

  @Test
  void invalidCsvReturns400() throws Exception {
    when(csvImportService.process(TEACHER, GID, UID))
        .thenThrow(new InvalidCsvException("Encabezado incorrecto"));
    mvc.perform(post(BASE + "/" + UID + "/process").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_CSV"));
  }

  @Test
  void invalidUploadIdReturns400() throws Exception {
    mvc.perform(post(BASE + "/bad-id/process").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(csvImportService);
  }

  @Test
  void unknownGroupReturns404() throws Exception {
    when(csvImportService.requestUpload(anyString(), anyString()))
        .thenThrow(new ResourceNotFoundException("El grupo no existe"));
    mvc.perform(post(BASE).header(USER, TEACHER))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void missingTeacherReturns401() throws Exception {
    mvc.perform(post(BASE))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    verifyNoInteractions(csvImportService);
  }
}
