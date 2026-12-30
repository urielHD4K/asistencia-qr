package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Datos de entrada para los generadores de reportes (XLSX y PDF).
 *
 * @param groupName nombre del grupo
 * @param subject materia
 * @param period periodo (AAAA-N)
 * @param range rango de fechas del reporte; {@code null} o sin límites significa todo el periodo
 * @param generatedAt instante de generación
 * @param summary resumen de asistencia calculado
 */
public record ReportData(
    String groupName,
    String subject,
    String period,
    DateRange range,
    Instant generatedAt,
    AttendanceSummary summary) {

  /** Valida los campos obligatorios. */
  public ReportData {
    Objects.requireNonNull(groupName, "groupName");
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(period, "period");
    Objects.requireNonNull(generatedAt, "generatedAt");
    Objects.requireNonNull(summary, "summary");
  }
}
