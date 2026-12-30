package com.urielhernandez.asistenciaqr.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;

/** Resolves the authenticated teacher (Cognito {@code sub}) of a request. */
@FunctionalInterface
public interface TeacherIdResolver {

  /**
   * Resolves the teacher id.
   *
   * @param request incoming request
   * @return the teacher id, or empty if the request is not authenticated
   */
  Optional<String> resolve(HttpServletRequest request);
}
