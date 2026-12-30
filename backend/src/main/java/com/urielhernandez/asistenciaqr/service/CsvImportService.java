package com.urielhernandez.asistenciaqr.service;

import java.time.Instant;
import java.util.List;

/** Importación de alumnos desde CSV (requisitos 4.1 a 4.6). */
public interface CsvImportService {

  /**
   * Genera una URL prefirmada para subir el CSV.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @return datos de la carga
   */
  UploadTicket requestUpload(String teacherId, String groupId);

  /**
   * Procesa un CSV subido y borra el archivo, haya o no errores.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @param uploadId id devuelto por {@link #requestUpload(String, String)}
   * @return resumen de la importación
   */
  CsvImportResult process(String teacherId, String groupId, String uploadId);

  /**
   * Datos para subir un CSV.
   *
   * @param uploadId id de la carga
   * @param url URL prefirmada PUT
   * @param expiresAt vencimiento de la URL
   */
  record UploadTicket(String uploadId, String url, Instant expiresAt) {}

  /**
   * Fila rechazada.
   *
   * @param line número de línea del archivo
   * @param reason motivo
   */
  record RejectedRow(int line, String reason) {}

  /**
   * Resultado de la importación.
   *
   * @param enrolled alumnos inscritos
   * @param rejected filas rechazadas
   * @param rejectedRows detalle de las rechazadas
   */
  record CsvImportResult(int enrolled, int rejected, List<RejectedRow> rejectedRows) {}
}
