package com.urielhernandez.asistenciaqr.dto;

import java.util.List;

/**
 * Resumen de una importación CSV (requisitos 4.3 y 4.4).
 *
 * @param enrolled alumnos inscritos
 * @param rejected filas rechazadas
 * @param rejectedRows detalle de las rechazadas
 */
public record CsvImportResponse(
    int enrolled, int rejected, List<RejectedRowResponse> rejectedRows) {

  /**
   * Fila rechazada.
   *
   * @param line número de línea del archivo
   * @param reason motivo
   */
  public record RejectedRowResponse(int line, String reason) {}
}
