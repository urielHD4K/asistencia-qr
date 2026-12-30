package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import java.time.Instant;
import java.util.List;

/**
 * Lista de asistencia de una sesión para el profesor.
 *
 * @param sessionStatus estado efectivo de la sesión
 * @param blockedAttempts intentos bloqueados por Id_Dispositivo repetido
 * @param entries una fila por alumno inscrito
 */
public record SessionAttendanceResponse(
    SessionStatus sessionStatus, int blockedAttempts, List<Entry> entries) {

  /** Copia defensiva de las filas. */
  public SessionAttendanceResponse {
    entries = List.copyOf(entries);
  }

  /**
   * Fila de un alumno.
   *
   * @param matricula matrícula
   * @param name nombre
   * @param status etiqueta en español, o {@code null} si está pendiente
   * @param recordedAt instante del registro, o {@code null}
   * @param manual si proviene de una corrección manual
   */
  public record Entry(
      String matricula, String name, String status, Instant recordedAt, boolean manual) {}
}
