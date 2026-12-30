package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when the API must answer with code {@code QR_EXPIRED}. */
public class QrTokenExpiredException extends ApiException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public QrTokenExpiredException() {
    this("El código QR expiró o la sesión está cerrada");
  }

  /**
   * Creates the exception with a custom user message.
   *
   * @param message user-facing message in Spanish
   */
  public QrTokenExpiredException(String message) {
    super(HttpStatus.GONE, "QR_EXPIRED", message);
  }
}
