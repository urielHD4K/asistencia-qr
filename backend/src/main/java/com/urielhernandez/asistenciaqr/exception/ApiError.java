package com.urielhernandez.asistenciaqr.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Standard error body returned by the API.
 *
 * @param timestamp instant the error was produced
 * @param status HTTP status code
 * @param error HTTP reason phrase
 * @param code machine-readable error code
 * @param message human-readable message
 * @param path request path
 * @param fieldErrors invalid fields, only for validation errors
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
    Instant timestamp,
    int status,
    String error,
    String code,
    String message,
    String path,
    List<FieldError> fieldErrors) {

  /**
   * Builds an error without field errors.
   *
   * @param timestamp instant the error was produced
   * @param status HTTP status
   * @param code machine-readable error code
   * @param message human-readable message
   * @param path request path
   * @return the error body
   */
  public static ApiError of(
      Instant timestamp, HttpStatus status, String code, String message, String path) {
    return new ApiError(
        timestamp, status.value(), status.getReasonPhrase(), code, message, path, null);
  }

  /**
   * A single invalid field.
   *
   * @param field field name
   * @param message reason it is invalid
   */
  public record FieldError(String field, String message) {}
}
