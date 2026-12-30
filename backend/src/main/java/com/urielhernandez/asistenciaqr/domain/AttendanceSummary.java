package com.urielhernandez.asistenciaqr.domain;

import java.util.List;

/**
 * Resumen de asistencia de un grupo en un rango de fechas.
 *
 * @param range rango aplicado
 * @param sessions sesiones cerradas dentro del rango, en orden cronológico
 * @param students totales por alumno, en el orden de las inscripciones recibidas
 * @param groupPercentage promedio de los porcentajes no nulos de los alumnos con un decimal, o
 *     {@code null} si no hay sesiones cerradas o ningún alumno tiene sesiones aplicables
 */
public record AttendanceSummary(
    DateRange range,
    List<ClassSession> sessions,
    List<StudentAttendance> students,
    Double groupPercentage) {

  /** Copias defensivas. */
  public AttendanceSummary {
    sessions = List.copyOf(sessions);
    students = List.copyOf(students);
  }

  /** Número de sesiones cerradas en el rango. */
  public int closedSessionCount() {
    return sessions.size();
  }
}
