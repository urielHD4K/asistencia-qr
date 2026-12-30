package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.dto.ClassSessionResponse;
import com.urielhernandez.asistenciaqr.dto.SessionPageResponse;
import com.urielhernandez.asistenciaqr.dto.StartSessionRequest;
import com.urielhernandez.asistenciaqr.mapper.ClassSessionMapper;
import com.urielhernandez.asistenciaqr.service.ClassSessionService;
import com.urielhernandez.asistenciaqr.service.QrTicket;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.time.Clock;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Sesiones de clase de un grupo propio (requisitos 5 y 7.4). */
@RestController
@RequestMapping("/api/v1/groups/{gid}/sessions")
public class ClassSessionController {

  private static final String ULID_MESSAGE = "Debe ser un ULID válido";

  private final ClassSessionService sessionService;
  private final Clock clock;

  /**
   * Crea el controlador.
   *
   * @param sessionService casos de uso de sesiones
   * @param clock reloj para calcular el estado efectivo de las respuestas
   */
  public ClassSessionController(ClassSessionService sessionService, Clock clock) {
    this.sessionService = sessionService;
    this.clock = clock;
  }

  /**
   * Inicia una sesión. Un cuerpo ausente o campos nulos toman los valores por defecto.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param request duración y umbral, opcional
   * @return 201 con la sesión
   */
  @PostMapping
  public ResponseEntity<ClassSessionResponse> start(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @Valid @RequestBody(required = false) StartSessionRequest request) {
    ClassSession session =
        sessionService.start(teacherId, gid, ClassSessionMapper.toCommand(request));
    return ResponseEntity.created(URI.create("/api/v1/groups/" + gid + "/sessions/" + session.id()))
        .body(ClassSessionMapper.toResponse(session, clock.instant()));
  }

  /**
   * Historial de sesiones, 20 por página.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param cursor cursor opcional
   * @return la página
   */
  @GetMapping
  public SessionPageResponse history(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @RequestParam(required = false) String cursor) {
    return ClassSessionMapper.toPageResponse(
        sessionService.history(teacherId, gid, cursor), clock.instant());
  }

  /**
   * Cierra una sesión abierta.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param sid ULID de la sesión
   * @return la sesión cerrada
   */
  @PostMapping("/{sid}/close")
  public ClassSessionResponse close(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String sid) {
    return ClassSessionMapper.toResponse(
        sessionService.close(teacherId, gid, sid), clock.instant());
  }

  /**
   * Emite el QR vigente de una sesión abierta.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param sid ULID de la sesión
   * @return token, PNG y contadores
   */
  @GetMapping("/{sid}/qr")
  public QrTicket qr(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String sid) {
    return sessionService.issueQr(teacherId, gid, sid);
  }
}
