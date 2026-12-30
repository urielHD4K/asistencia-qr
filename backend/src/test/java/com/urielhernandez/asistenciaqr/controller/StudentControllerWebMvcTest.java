package com.urielhernandez.asistenciaqr.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.mapper.StudentMapperImpl;
import com.urielhernandez.asistenciaqr.service.StudentService;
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

/** Web layer tests for {@link StudentController}. */
@WebMvcTest(controllers = StudentController.class)
@Import({StudentMapperImpl.class, SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class StudentControllerWebMvcTest {

  private static final String USER = "X-Debug-User";
  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final String BASE = "/api/v1/groups/" + GID + "/students";
  private static final Instant AT = Instant.parse("2026-01-10T10:00:00Z");

  @Autowired MockMvc mvc;
  @MockBean StudentService studentService;

  private static Enrollment enrollment(String matricula, String name) {
    return new Enrollment(GID, matricula, name, null, AT);
  }

  @Test
  void addReturns201() throws Exception {
    when(studentService.add(TEACHER, GID, "a1234", "Ana López", "ana@x.mx"))
        .thenReturn(new Enrollment(GID, "A1234", "Ana López", "ana@x.mx", AT));
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"matricula\":\"a1234\",\"name\":\"Ana López\",\"email\":\"ana@x.mx\"}"))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", BASE + "/A1234"))
        .andExpect(jsonPath("$.matricula").value("A1234"))
        .andExpect(jsonPath("$.email").value("ana@x.mx"));
  }

  @Test
  void addWithInvalidBodyReturns400() throws Exception {
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"matricula\":\"a-1\",\"name\":\"A\",\"email\":\"bad\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(studentService);
  }

  @Test
  void addDuplicateReturns409() throws Exception {
    when(studentService.add(any(), any(), any(), any(), any()))
        .thenThrow(new ConflictException("El alumno ya está inscrito"));
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"matricula\":\"A1234\",\"name\":\"Ana\",\"email\":\"ana@x.mx\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));
  }

  @Test
  void addWithoutEmailReturns400() throws Exception {
    mvc.perform(
            post(BASE)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"matricula\":\"A1234\",\"name\":\"Ana\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
    verifyNoInteractions(studentService);
  }

  @Test
  void listReturnsServiceOrder() throws Exception {
    when(studentService.list(TEACHER, GID))
        .thenReturn(List.of(enrollment("B0002", "Álvaro"), enrollment("A0001", "Beatriz")));
    mvc.perform(get(BASE).header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].name").value("Álvaro"))
        .andExpect(jsonPath("$[1].name").value("Beatriz"));
  }

  @Test
  void listOfForeignGroupReturns404() throws Exception {
    when(studentService.list(anyString(), anyString()))
        .thenThrow(new ResourceNotFoundException("Grupo no encontrado"));
    mvc.perform(get(BASE).header(USER, TEACHER))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void invalidGroupIdReturns400() throws Exception {
    mvc.perform(get("/api/v1/groups/not-a-ulid/students").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(studentService);
  }

  @Test
  void removeReturns204() throws Exception {
    mvc.perform(delete(BASE + "/A1234").header(USER, TEACHER)).andExpect(status().isNoContent());
    verify(studentService).remove(TEACHER, GID, "A1234");
  }

  @Test
  void removeWithInvalidMatriculaReturns400() throws Exception {
    mvc.perform(delete(BASE + "/a_1").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(studentService);
  }

  @Test
  void anonymizeReturns204() throws Exception {
    mvc.perform(delete("/api/v1/students/A1234").header(USER, TEACHER))
        .andExpect(status().isNoContent());
    verify(studentService).anonymize(TEACHER, "A1234");
  }

  @Test
  void anonymizeUnknownStudentReturns404() throws Exception {
    doThrow(new ResourceNotFoundException("Alumno no encontrado"))
        .when(studentService)
        .anonymize(eq(TEACHER), anyString());
    mvc.perform(delete("/api/v1/students/Z9999").header(USER, TEACHER))
        .andExpect(status().isNotFound());
  }

  @Test
  void missingTeacherReturns401() throws Exception {
    mvc.perform(get(BASE))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    verifyNoInteractions(studentService);
  }
}
