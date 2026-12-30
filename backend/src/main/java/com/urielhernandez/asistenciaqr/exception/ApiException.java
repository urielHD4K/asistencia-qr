package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Base class for domain exceptions that map to a specific HTTP status and error code. */
public abstract class ApiException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final HttpStatus status;
  private final String code;

  /**
   * Creates the exception.
   *
   * @param status HTTP status to answer with
   * @param code machine-readable error code
   * @param message user-facing message in Spanish
   */
  protected ApiException(HttpStatus status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  /**
   * Returns the HTTP status.
   *
   * @return the status
   */
  public HttpStatus getStatus() {
    return status;
  }

  /**
   * Returns the machine-readable error code.
   *
   * @return the code
   */
  public String getCode() {
    return code;
  }
}
