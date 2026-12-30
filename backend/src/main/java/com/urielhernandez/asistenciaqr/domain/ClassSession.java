package com.urielhernandez.asistenciaqr.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * Sesión_Clase de un grupo.
 *
 * @param id ULID de la sesión
 * @param groupId ULID del grupo
 * @param groupName nombre del grupo al iniciar la sesión
 * @param startedAt inicio de la sesión
 * @param durationMinutes duración de 1 a 30 minutos
 * @param lateThresholdMinutes umbral de retardo de 0 a duración - 1
 * @param closedAt cierre manual, o {@code null} si no se cerró manualmente
 * @param blockedAttempts intentos rechazados por dispositivo ya usado
 */
public record ClassSession(
    String id,
    String groupId,
    String groupName,
    Instant startedAt,
    int durationMinutes,
    int lateThresholdMinutes,
    Instant closedAt,
    int blockedAttempts) {

  /**
   * Fin programado de la sesión.
   *
   * @return {@code startedAt + durationMinutes}
   */
  public Instant endsAt() {
    return startedAt.plus(Duration.ofMinutes(durationMinutes));
  }

  /**
   * Estado efectivo en un instante dado.
   *
   * @param now instante de referencia
   * @return CLOSED si se cerró manualmente o ya pasó su fin; OPEN en otro caso
   */
  public SessionStatus effectiveStatus(Instant now) {
    return closedAt != null || !now.isBefore(endsAt()) ? SessionStatus.CLOSED : SessionStatus.OPEN;
  }
}
