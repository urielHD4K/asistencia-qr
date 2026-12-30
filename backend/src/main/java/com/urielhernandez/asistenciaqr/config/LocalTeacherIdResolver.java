package com.urielhernandez.asistenciaqr.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;

/**
 * Resolver for the {@code local} profile only: uses the API Gateway context if present and
 * otherwise the {@code X-Debug-User} header.
 */
public class LocalTeacherIdResolver implements TeacherIdResolver {

  /** Header with the simulated teacher id. */
  public static final String DEBUG_USER_HEADER = "X-Debug-User";

  private final TeacherIdResolver delegate;

  /**
   * Creates the resolver.
   *
   * @param delegate resolver tried first
   */
  public LocalTeacherIdResolver(TeacherIdResolver delegate) {
    this.delegate = delegate;
  }

  @Override
  public Optional<String> resolve(HttpServletRequest request) {
    return delegate
        .resolve(request)
        .or(
            () ->
                Optional.ofNullable(request.getHeader(DEBUG_USER_HEADER))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty()));
  }
}
