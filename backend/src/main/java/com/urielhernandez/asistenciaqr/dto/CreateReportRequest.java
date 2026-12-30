package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.domain.ReportFormat;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Petición de reporte (requisito 9.1). Las fechas son {@code yyyy-MM-dd} opcionales.
 *
 * @param format PDF o XLSX
 * @param from fecha inicial inclusiva
 * @param to fecha final inclusiva
 */
public record CreateReportRequest(
    @NotNull(message = "Debe ser PDF o XLSX") ReportFormat format,
    @Pattern(regexp = DATE, message = DATE_MESSAGE) String from,
    @Pattern(regexp = DATE, message = DATE_MESSAGE) String to) {

  /** Expresión regular de una fecha. */
  public static final String DATE = "^\\d{4}-\\d{2}-\\d{2}$";

  /** Mensaje para una fecha mal formada. */
  public static final String DATE_MESSAGE = "Debe ser una fecha con formato AAAA-MM-DD";
}
