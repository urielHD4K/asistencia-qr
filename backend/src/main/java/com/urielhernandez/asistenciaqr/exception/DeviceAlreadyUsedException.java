package com.urielhernandez.asistenciaqr.exception;

import org.springframework.http.HttpStatus;

/** Thrown when the API must answer with code {@code DEVICE_ALREADY_USED}. */
public class DeviceAlreadyUsedException extends ApiException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception with the default user message. */
  public DeviceAlreadyUsedException() {
    this("Este dispositivo ya registró a otro alumno en esta sesión");
  }

  /**
   * Creates the exception with a custom user message.
   *
   * @param message user-facing message in Spanish
   */
  public DeviceAlreadyUsedException(String message) {
    super(HttpStatus.CONFLICT, "DEVICE_ALREADY_USED", message);
  }
}
