package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportFormat;
import java.time.Instant;

/** Generación de reportes de asistencia descargables (requisito 9). */
public interface ReportService {

  /**
   * Genera un reporte, lo guarda en S3 y devuelve una URL de descarga temporal.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo; uno ajeno o inexistente produce 404
   * @param format formato del archivo
   * @param range rango inclusivo; extremos nulos sin límite
   * @return datos de descarga
   */
  ReportTicket generate(String teacherId, String groupId, ReportFormat format, DateRange range);

  /**
   * Reporte listo para descargar.
   *
   * @param url URL GET prefirmada
   * @param expiresAt vencimiento de la URL
   * @param fileName nombre amigable del archivo
   */
  record ReportTicket(String url, Instant expiresAt, String fileName) {}
}
