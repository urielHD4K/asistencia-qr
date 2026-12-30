package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when the API must answer with code {@code RATE_LIMITED}. */
public class RateLimitExceededException extends ApiException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public RateLimitExceededException() {
    this("Demasiados intentos, espera un minuto");
  }

  /**
   * Creates the exception with a custom user message.
   *
   * @param message user-facing message in Spanish
   */
  public RateLimitExceededException(String message) {
    super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message);
  }
}
