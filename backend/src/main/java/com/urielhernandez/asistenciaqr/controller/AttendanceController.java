package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.dto.CorrectAttendanceRequest;
import com.urielhernandez.asistenciaqr.dto.SessionAttendanceResponse;
import com.urielhernandez.asistenciaqr.dto.validation.Matricula;
import com.urielhernandez.asistenciaqr.mapper.AttendanceMapper;
import com.urielhernandez.asistenciaqr.service.AttendanceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.Clock;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lista y corrección de asistencia de una sesión propia (requisitos 5.9 y 7.1 a 7.3). */
@RestController
@RequestMapping("/api/v1/groups/{gid}/sessions/{sid}/attendance")
public class AttendanceController {

  private static final String ULID_MESSAGE = "Debe ser un ULID válido";

  private final AttendanceService attendanceService;
  private final Clock clock;

  /**
   * Crea el controlador.
   *
   * @param attendanceService casos de uso de asistencia
   * @param clock reloj para el estado efectivo de la sesión
   */
  public AttendanceController(AttendanceService attendanceService, Clock clock) {
    this.attendanceService = attendanceService;
    this.clock = clock;
  }

  /**
   * Lista de asistencia con ausencias derivadas.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param sid ULID de la sesión
   * @return la lista
   */
  @GetMapping
  public SessionAttendanceResponse list(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String sid) {
    return AttendanceMapper.toResponse(
        attendanceService.listBySession(teacherId, gid, sid), clock.instant());
  }

  /**
   * Corrige manualmente el estado de un alumno.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param sid ULID de la sesión
   * @param matricula matrícula del alumno
   * @param request estado nuevo
   * @return la fila corregida, con el nombre del alumno
   */
  @PutMapping("/{matricula}")
  public SessionAttendanceResponse.Entry correct(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String sid,
      @PathVariable @Matricula String matricula,
      @Valid @RequestBody CorrectAttendanceRequest request) {
    return AttendanceMapper.toEntry(
        attendanceService.correct(teacherId, gid, sid, matricula, request.toStatus()));
  }
}
