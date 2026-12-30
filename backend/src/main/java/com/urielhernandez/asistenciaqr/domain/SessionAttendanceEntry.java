package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;

/**
 * Fila de asistencia de un alumno inscrito en una sesión, con ausencias derivadas.
 *
 * @param matricula matrícula del alumno
 * @param name nombre del alumno
 * @param status estado; {@code null} significa pendiente (sesión abierta y sin registro)
 * @param recordedAt instante del registro, o {@code null} si no hay registro
 * @param manual si el estado proviene de una corrección manual
 */
public record SessionAttendanceEntry(
    String matricula, String name, AttendanceStatus status, Instant recordedAt, boolean manual) {

  /** Indica si la fila está pendiente (sesión abierta sin registro). */
  public boolean pending() {
    return status == null;
  }
}
