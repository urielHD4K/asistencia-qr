package com.urielhernandez.asistenciaqr.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Totales de asistencia de un alumno en un rango.
 *
 * @param matricula matrícula del alumno
 * @param name nombre del alumno
 * @param email correo, puede ser nulo
 * @param present sesiones con PRESENTE
 * @param late sesiones con RETARDO
 * @param absent sesiones con AUSENTE (incluidas las derivadas)
 * @param excused sesiones con JUSTIFICADO
 * @param applicableSessions sesiones cerradas del rango iniciadas después de su inscripción
 * @param percentage Porcentaje_Asistencia con un decimal, o {@code null} sin sesiones aplicables
 * @param statusBySession estado por id de sesión, en orden cronológico; solo sesiones aplicables
 */
public record StudentAttendance(
    String matricula,
    String name,
    String email,
    int present,
    int late,
    int absent,
    int excused,
    int applicableSessions,
    Double percentage,
    Map<String, AttendanceStatus> statusBySession) {

  /** Copia defensiva del detalle por sesión. */
  public StudentAttendance {
    statusBySession = Collections.unmodifiableMap(new LinkedHashMap<>(statusBySession));
  }
}
