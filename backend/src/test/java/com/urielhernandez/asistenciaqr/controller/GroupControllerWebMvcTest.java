package com.urielhernandez.asistenciaqr.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.mapper.GroupMapperImpl;
import com.urielhernandez.asistenciaqr.service.DashboardService;
import com.urielhernandez.asistenciaqr.service.GroupCommand;
import com.urielhernandez.asistenciaqr.service.GroupService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer tests for {@link GroupController}. */
@WebMvcTest(controllers = GroupController.class)
@Import({GroupMapperImpl.class, SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("local")
class GroupControllerWebMvcTest {

  private static final String USER = "X-Debug-User";
  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final String BODY =
      "{\"name\":\"  Grupo A \",\"subject\":\"Cálculo\",\"period\":\"2026-1\"}";
  private static final Group GROUP =
      new Group(
          GID, TEACHER, "Grupo A", "Cálculo", "2026-1", Instant.parse("2026-01-10T10:00:00Z"));

  @Autowired MockMvc mvc;
  @MockBean GroupService groupService;

  @MockBean DashboardService dashboardService;

  @Test
  void listIncludesAttendancePercentage() throws Exception {
    Group other =
        new Group(
            "01JABCDEFGHJKMNPQRSTVWXYZ1",
            TEACHER,
            "Grupo B",
            "Física",
            "2026-1",
            GROUP.createdAt());
    when(groupService.list(TEACHER)).thenReturn(List.of(GROUP, other));
    when(dashboardService.groupPercentages(TEACHER)).thenReturn(Map.of(GID, 87.5));

    mvc.perform(get("/api/v1/groups").header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].attendancePercentage").value(87.5))
        .andExpect(jsonPath("$[1].attendancePercentage").isEmpty());
  }

  @Test
  void createReturns201WithLocation() throws Exception {
    when(groupService.create(eq(TEACHER), any())).thenReturn(GROUP);
    mvc.perform(
            post("/api/v1/groups")
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "/api/v1/groups/" + GID))
        .andExpect(jsonPath("$.id").value(GID))
        .andExpect(jsonPath("$.name").value("Grupo A"));
    verify(groupService).create(TEACHER, new GroupCommand("Grupo A", "Cálculo", "2026-1"));
  }

  @Test
  void listReturns200() throws Exception {
    when(groupService.list(TEACHER)).thenReturn(List.of(GROUP));
    mvc.perform(get("/api/v1/groups").header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(GID))
        .andExpect(jsonPath("$[0].period").value("2026-1"));
  }

  @Test
  void getReturns200() throws Exception {
    when(groupService.get(TEACHER, GID)).thenReturn(GROUP);
    mvc.perform(get("/api/v1/groups/" + GID).header(USER, TEACHER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subject").value("Cálculo"));
  }

  @Test
  void updateReturns200() throws Exception {
    when(groupService.update(eq(TEACHER), eq(GID), any())).thenReturn(GROUP);
    mvc.perform(
            put("/api/v1/groups/" + GID)
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(GID));
  }

  @Test
  void deleteReturns204() throws Exception {
    mvc.perform(delete("/api/v1/groups/" + GID).header(USER, TEACHER))
        .andExpect(status().isNoContent());
    verify(groupService).delete(TEACHER, GID);
  }

  @Test
  void invalidBodyReturns400WithFieldErrors() throws Exception {
    mvc.perform(
            post("/api/v1/groups")
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"ab\",\"subject\":\"Cálculo\",\"period\":\"2026-4\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.fieldErrors[*].field").value(hasItem("name")))
        .andExpect(jsonPath("$.fieldErrors[*].field").value(hasItem("period")));
    verifyNoInteractions(groupService);
  }

  @Test
  void invalidGroupIdReturns400() throws Exception {
    mvc.perform(get("/api/v1/groups/not-a-ulid").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(groupService);
  }

  @Test
  void accentedValidationMessageIsUtf8() throws Exception {
    mvc.perform(get("/api/v1/groups/not-a-ulid").header(USER, TEACHER))
        .andExpect(status().isBadRequest())
        .andExpect(header().string("Content-Type", containsString("charset=UTF-8")))
        .andExpect(content().string(containsString("Debe ser un ULID válido")));
  }

  @Test
  void foreignOrMissingGroupReturns404() throws Exception {
    when(groupService.get(anyString(), anyString())).thenThrow(new ResourceNotFoundException());
    mvc.perform(get("/api/v1/groups/" + GID).header(USER, TEACHER))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void deleteForeignGroupReturns404() throws Exception {
    doThrow(new ResourceNotFoundException()).when(groupService).delete(TEACHER, GID);
    mvc.perform(delete("/api/v1/groups/" + GID).header(USER, TEACHER))
        .andExpect(status().isNotFound());
  }

  @Test
  void duplicateNameReturns409() throws Exception {
    when(groupService.create(eq(TEACHER), any())).thenThrow(new ConflictException());
    mvc.perform(
            post("/api/v1/groups")
                .header(USER, TEACHER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));
  }

  @Test
  void missingUserReturns401() throws Exception {
    mvc.perform(get("/api/v1/groups"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    verifyNoInteractions(groupService);
  }
}
