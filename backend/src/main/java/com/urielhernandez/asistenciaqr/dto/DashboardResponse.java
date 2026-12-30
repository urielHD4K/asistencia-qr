package com.urielhernandez.asistenciaqr.dto;

import java.util.List;

/**
 * Dashboard de asistencia de un grupo.
 *
 * @param groupPercentage promedio del grupo, o {@code null} si no hay sesiones cerradas
 * @param closedSessions sesiones cerradas en el rango
 * @param students totales por alumno
 */
public record DashboardResponse(
    Double groupPercentage, int closedSessions, List<StudentStats> students) {

  /**
   * Totales de un alumno.
   *
   * @param matricula matrícula
   * @param name nombre
   * @param present sesiones PRESENTE
   * @param late sesiones RETARDO
   * @param absent sesiones AUSENTE
   * @param excused sesiones JUSTIFICADO
   * @param sessions sesiones aplicables al alumno
   * @param percentage porcentaje con un decimal, o {@code null} sin sesiones aplicables
   */
  public record StudentStats(
      String matricula,
      String name,
      int present,
      int late,
      int absent,
      int excused,
      int sessions,
      Double percentage) {}
}
