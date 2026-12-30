package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.exception.InvalidDateRangeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

/**
 * Conversión de fechas {@code yyyy-MM-dd} de la API a {@link DateRange}, compartida por el
 * dashboard y los reportes. Las fechas se interpretan en {@code America/Mexico_City}: {@code from}
 * cuenta desde el inicio de su día y {@code to} hasta el final de su día, ambos inclusivos.
 */
final class DateRangeParams {

  /** Zona horaria con la que se interpretan las fechas. */
  static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

  /** Expresión regular de una fecha. */
  static final String DATE = "^\\d{4}-\\d{2}-\\d{2}$";

  /** Mensaje para una fecha mal formada. */
  static final String DATE_MESSAGE = "Debe ser una fecha con formato AAAA-MM-DD";

  private DateRangeParams() {}

  /**
   * Convierte dos fechas opcionales en un rango.
   *
   * @param from fecha inicial o {@code null}/vacía
   * @param to fecha final o {@code null}/vacía
   * @return rango inclusivo
   * @throws InvalidDateRangeException si una fecha no existe o {@code from > to}
   */
  static DateRange parse(String from, String to) {
    return toRange(parseDate(from), parseDate(to));
  }

  private static LocalDate parseDate(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      throw new InvalidDateRangeException(DATE_MESSAGE);
    }
  }

  /**
   * Convierte fechas locales en un rango de instantes.
   *
   * @param from fecha inicial o {@code null}
   * @param to fecha final o {@code null}
   * @return rango inclusivo
   */
  static DateRange toRange(LocalDate from, LocalDate to) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new InvalidDateRangeException();
    }
    Instant start = from == null ? null : from.atStartOfDay(ZONE).toInstant();
    Instant end = to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toInstant().minusMillis(1);
    return new DateRange(start, end);
  }
}
