package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import java.util.Map;

/** Porcentajes de asistencia (requisito 8). Un grupo ajeno se trata como inexistente. */
public interface DashboardService {

  /**
   * Resumen de asistencia de un grupo propio en un rango.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @param range rango inclusivo sobre el inicio de la sesión; extremos nulos sin límite
   * @return resumen con totales y porcentajes
   */
  AttendanceSummary summary(String teacherId, String groupId, DateRange range);

  /**
   * Carga los datos de un reporte. Lo reutiliza {@code ReportService} (requisito 9) para que el
   * dashboard y los reportes calculen exactamente lo mismo.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @param range rango inclusivo; extremos nulos sin límite
   * @return datos del grupo y su resumen
   */
  ReportData loadReportData(String teacherId, String groupId, DateRange range);

  /**
   * Porcentaje de asistencia de cada grupo del profesor sin filtro de fechas (requisito 8.8).
   *
   * <p>Costo: tres consultas por grupo (inscritos, sesiones y registros). Es aceptable para el
   * volumen de la demo; con muchos grupos convendría materializar el porcentaje.
   *
   * @param teacherId {@code sub} del profesor
   * @return id de grupo a porcentaje, con valor {@code null} si el grupo no tiene sesiones cerradas
   */
  Map<String, Double> groupPercentages(String teacherId);
}
