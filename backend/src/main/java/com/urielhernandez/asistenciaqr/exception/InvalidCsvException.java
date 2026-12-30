package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when the API must answer with code {@code INVALID_CSV}. */
public class InvalidCsvException extends ApiException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public InvalidCsvException() {
    this("El archivo CSV no es válido");
  }

  /**
   * Creates the exception with a custom user message.
   *
   * @param message user-facing message in Spanish
   */
  public InvalidCsvException(String message) {
    super(HttpStatus.BAD_REQUEST, "INVALID_CSV", message);
  }
}
