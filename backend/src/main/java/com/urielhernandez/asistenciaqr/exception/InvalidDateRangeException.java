package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Rango de fechas con {@code from} posterior a {@code to}. Se responde 400 VALIDATION_ERROR. */
public class InvalidDateRangeException extends ApiException {

  private static final long serialVersionUID = 1L;

  /** Crea la excepción con el mensaje estándar. */
  public InvalidDateRangeException() {
    super(
        HttpStatus.BAD_REQUEST,
        "VALIDATION_ERROR",
        "La fecha inicial no puede ser posterior a la final");
  }

  /**
   * Crea la excepción con un mensaje propio, p. ej. para una fecha inexistente.
   *
   * @param message mensaje para el cliente
   */
  public InvalidDateRangeException(String message) {
    super(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
  }
}
