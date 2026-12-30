package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when the API must answer with code {@code NOT_FOUND}. */
public class ResourceNotFoundException extends ApiException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public ResourceNotFoundException() {
    this("El recurso solicitado no existe");
  }

  /**
   * Creates the exception with a custom user message.
   *
   * @param message user-facing message in Spanish
   */
  public ResourceNotFoundException(String message) {
    super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
  }
}
