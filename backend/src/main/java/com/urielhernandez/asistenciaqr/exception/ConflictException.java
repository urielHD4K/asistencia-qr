package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when the API must answer with code {@code CONFLICT}. */
public class ConflictException extends ApiException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public ConflictException() {
    this("El recurso ya existe o está en un estado incompatible");
  }

  /**
   * Creates the exception with a custom user message.
   *
   * @param message user-facing message in Spanish
   */
  public ConflictException(String message) {
    super(HttpStatus.CONFLICT, "CONFLICT", message);
  }
}
