package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a pagination cursor is malformed or belongs to another resource (400). */
public class InvalidCursorException extends ApiException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public InvalidCursorException() {
    super(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "El cursor de paginación no es válido");
  }
}
