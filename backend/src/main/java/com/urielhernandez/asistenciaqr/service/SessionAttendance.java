package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import java.util.List;

/**
 * Lista de asistencia de una sesión con ausencias derivadas (requisitos 5.9 y 7.1).
 *
 * @param session sesión consultada
 * @param entries una fila por alumno inscrito aplicable
 * @param blockedAttempts intentos rechazados por Id_Dispositivo repetido
 */
public record SessionAttendance(
    ClassSession session, List<SessionAttendanceEntry> entries, int blockedAttempts) {

  /** Copia defensiva de las filas. */
  public SessionAttendance {
    entries = List.copyOf(entries);
  }
}
