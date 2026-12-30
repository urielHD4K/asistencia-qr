package com.urielhernandez.asistenciaqr.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Translates exceptions into the standard {@link ApiError} body. */
@RestControllerAdvice
public class GlobalExceptionHandler {
  static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  static final String VALIDATION_MESSAGE = "La petición contiene campos inválidos";
  static final String INTERNAL_MESSAGE = "Ocurrió un error inesperado";

  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private final Clock clock;

  /**
   * Creates the handler.
   *
   * @param clock clock used for error timestamps
   */
  public GlobalExceptionHandler(Clock clock) {
    this.clock = clock;
  }

  /**
   * Handles domain exceptions.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ApiError> handleApi(ApiException ex, HttpServletRequest request) {
    if (ex.getStatus().is5xxServerError()) {
      logServerError(ex);
    }
    return build(ex.getStatus(), ex.getCode(), ex.getMessage(), request, null);
  }

  /**
   * Handles Bean Validation errors on request bodies.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> handleBodyValidation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    List<ApiError.FieldError> fields =
        ex.getBindingResult().getFieldErrors().stream()
            .map(f -> new ApiError.FieldError(f.getField(), f.getDefaultMessage()))
            .toList();
    return validation(request, fields);
  }

  /**
   * Handles method-level validation errors (path and query parameters).
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(HandlerMethodValidationException.class)
  public ResponseEntity<ApiError> handleMethodValidation(
      HandlerMethodValidationException ex, HttpServletRequest request) {
    List<ApiError.FieldError> fields =
        ex.getAllValidationResults().stream()
            .flatMap(
                r ->
                    r.getResolvableErrors().stream()
                        .map(
                            e ->
                                new ApiError.FieldError(
                                    r.getMethodParameter().getParameterName(),
                                    e.getDefaultMessage())))
            .toList();
    return validation(request, fields);
  }

  /**
   * Handles constraint violations raised outside Spring MVC binding.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ApiError> handleConstraintViolation(
      ConstraintViolationException ex, HttpServletRequest request) {
    List<ApiError.FieldError> fields =
        ex.getConstraintViolations().stream()
            .map(
                v ->
                    new ApiError.FieldError(
                        lastNode(v.getPropertyPath().toString()), v.getMessage()))
            .toList();
    return validation(request, fields);
  }

  /**
   * Handles a parameter that cannot be converted to the expected type.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ApiError> handleTypeMismatch(
      MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
    return validation(
        request, List.of(new ApiError.FieldError(ex.getName(), "Tiene un formato inválido")));
  }

  /**
   * Handles a missing required query parameter.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(MissingServletRequestParameterException.class)
  public ResponseEntity<ApiError> handleMissingParameter(
      MissingServletRequestParameterException ex, HttpServletRequest request) {
    return validation(
        request, List.of(new ApiError.FieldError(ex.getParameterName(), "Es obligatorio")));
  }

  /**
   * Handles malformed JSON bodies.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> handleUnreadable(
      HttpMessageNotReadableException ex, HttpServletRequest request) {
    return build(
        HttpStatus.BAD_REQUEST,
        VALIDATION_ERROR,
        "El cuerpo de la petición no es JSON válido",
        request,
        null);
  }

  /**
   * Handles unknown routes.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiError> handleNoResource(
      NoResourceFoundException ex, HttpServletRequest request) {
    return build(
        HttpStatus.NOT_FOUND, "NOT_FOUND", "El recurso solicitado no existe", request, null);
  }

  /**
   * Handles any other exception with a generic message.
   *
   * @param ex exception
   * @param request current request
   * @return error response
   */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
    logServerError(ex);
    return build(
        HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", INTERNAL_MESSAGE, request, null);
  }

  private void logServerError(Exception ex) {
    LOG.error(
        "Unhandled error requestId={} exception={}",
        MDC.get("requestId"),
        ex.getClass().getName(),
        ex);
  }

  private ResponseEntity<ApiError> validation(
      HttpServletRequest request, List<ApiError.FieldError> fields) {
    return build(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, VALIDATION_MESSAGE, request, fields);
  }

  private ResponseEntity<ApiError> build(
      HttpStatus status,
      String code,
      String message,
      HttpServletRequest request,
      List<ApiError.FieldError> fields) {
    ApiError body =
        new ApiError(
            clock.instant(),
            status.value(),
            status.getReasonPhrase(),
            code,
            message,
            request.getRequestURI(),
            fields);
    return ResponseEntity.status(status).body(body);
  }

  private static String lastNode(String path) {
    int dot = path.lastIndexOf('.');
    return dot < 0 ? path : path.substring(dot + 1);
  }
}
