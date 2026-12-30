package com.urielhernandez.asistenciaqr.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.urielhernandez.asistenciaqr.exception.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Requires an authenticated teacher on every {@code /api/v1/**} route except {@code
 * /api/v1/public/**} and CORS preflights. Stores the id in the {@link #TEACHER_ID_ATTRIBUTE}
 * request attribute or answers 401 with the standard error body.
 */
public class TeacherAuthenticationFilter extends OncePerRequestFilter {

  /** Request attribute holding the authenticated teacher id. */
  public static final String TEACHER_ID_ATTRIBUTE = "asistenciaqr.teacherId";

  private static final String API_PREFIX = "/api/v1/";
  private static final String PUBLIC_PREFIX = "/api/v1/public/";

  private final TeacherIdResolver resolver;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  /**
   * Creates the filter.
   *
   * @param resolver teacher id resolver
   * @param objectMapper JSON mapper for the error body
   * @param clock clock for the error timestamp
   */
  public TeacherAuthenticationFilter(
      TeacherIdResolver resolver, ObjectMapper objectMapper, Clock clock) {
    this.resolver = resolver;
    this.objectMapper = objectMapper;
    this.clock = clock;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    return !path.startsWith(API_PREFIX)
        || path.startsWith(PUBLIC_PREFIX)
        || "OPTIONS".equalsIgnoreCase(request.getMethod());
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Optional<String> teacherId = resolver.resolve(request);
    if (teacherId.isEmpty()) {
      writeUnauthorized(request, response);
      return;
    }
    request.setAttribute(TEACHER_ID_ATTRIBUTE, teacherId.get());
    chain.doFilter(request, response);
  }

  private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    final ApiError body =
        ApiError.of(
            clock.instant(),
            HttpStatus.UNAUTHORIZED,
            "UNAUTHORIZED",
            "Se requiere autenticación",
            request.getRequestURI());
    response.setStatus(HttpStatus.UNAUTHORIZED.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    objectMapper.writeValue(response.getOutputStream(), body);
  }
}
