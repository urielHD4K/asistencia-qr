package com.urielhernandez.asistenciaqr.mapper;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Page;
import com.urielhernandez.asistenciaqr.dto.ClassSessionResponse;
import com.urielhernandez.asistenciaqr.dto.SessionPageResponse;
import com.urielhernandez.asistenciaqr.dto.StartSessionRequest;
import com.urielhernandez.asistenciaqr.service.StartSessionCommand;
import java.time.Instant;

/**
 * Conversión manual entre sesiones de dominio y DTO. Es manual porque el estado efectivo depende
 * del instante actual, que el controlador obtiene del {@link java.time.Clock} inyectable y pasa
 * como argumento; así el mapper sigue siendo una función pura.
 */
public final class ClassSessionMapper {

  private ClassSessionMapper() {}

  /**
   * Convierte la petición en comando; una petición nula usa los valores por defecto.
   *
   * @param request petición validada o {@code null}
   * @return el comando
   */
  public static StartSessionCommand toCommand(StartSessionRequest request) {
    return request == null
        ? new StartSessionCommand(null, null)
        : new StartSessionCommand(request.durationMinutes(), request.lateThresholdMinutes());
  }

  /**
   * Convierte una sesión calculando su estado efectivo.
   *
   * @param session sesión
   * @param now instante de referencia
   * @return el DTO
   */
  public static ClassSessionResponse toResponse(ClassSession session, Instant now) {
    return new ClassSessionResponse(
        session.id(),
        session.startedAt(),
        session.endsAt(),
        session.durationMinutes(),
        session.lateThresholdMinutes(),
        session.effectiveStatus(now),
        session.closedAt(),
        session.blockedAttempts());
  }

  /**
   * Convierte una página del historial.
   *
   * @param page página de dominio
   * @param now instante de referencia
   * @return el DTO
   */
  public static SessionPageResponse toPageResponse(Page<ClassSession> page, Instant now) {
    return new SessionPageResponse(
        page.items().stream().map(s -> toResponse(s, now)).toList(), page.nextCursor());
  }
}
