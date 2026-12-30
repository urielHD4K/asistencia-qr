package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;

/**
 * Rango de fechas inclusivo. Un extremo nulo significa sin límite por ese lado.
 *
 * @param from inicio inclusivo, o {@code null}
 * @param to fin inclusivo, o {@code null}
 */
public record DateRange(Instant from, Instant to) {

  /** Rango sin límites. */
  public static DateRange unbounded() {
    return new DateRange(null, null);
  }

  /**
   * Indica si un instante cae dentro del rango.
   *
   * @param instant instante a evaluar
   * @return {@code true} si {@code from <= instant <= to} con extremos nulos ignorados
   */
  public boolean contains(Instant instant) {
    return (from == null || !instant.isBefore(from)) && (to == null || !instant.isAfter(to));
  }
}
