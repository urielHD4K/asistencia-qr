package com.urielhernandez.asistenciaqr.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerTest {
  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private final GlobalExceptionHandler handler =
      new GlobalExceptionHandler(Clock.fixed(NOW, ZoneOffset.UTC));
  private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/x");

  @Test
  void mapsDomainExceptionsToStatusAndCode() {
    assertMapped(new ResourceNotFoundException(), 404, "NOT_FOUND");
    assertMapped(new ConflictException(), 409, "CONFLICT");
    assertMapped(new DeviceAlreadyUsedException(), 409, "DEVICE_ALREADY_USED");
    assertMapped(new QrTokenExpiredException(), 410, "QR_EXPIRED");
    assertMapped(new InvalidCsvException("Encabezado inválido"), 400, "INVALID_CSV");
    assertMapped(new RateLimitExceededException(), 429, "RATE_LIMITED");
  }

  @Test
  void unexpectedErrorHidesDetails() {
    ResponseEntity<ApiError> r =
        handler.handleUnexpected(new IllegalStateException("secret detail"), request);
    assertThat(r.getStatusCode().value()).isEqualTo(500);
    assertThat(r.getBody().code()).isEqualTo("INTERNAL_ERROR");
    assertThat(r.getBody().message()).doesNotContain("secret");
    assertThat(r.getBody().timestamp()).isEqualTo(NOW);
    assertThat(r.getBody().path()).isEqualTo("/api/v1/x");
  }

  private void assertMapped(ApiException ex, int status, String code) {
    ResponseEntity<ApiError> r = handler.handleApi(ex, request);
    assertThat(r.getStatusCode().value()).isEqualTo(status);
    assertThat(r.getBody().code()).isEqualTo(code);
    assertThat(r.getBody().message()).isNotBlank();
    assertThat(r.getBody().fieldErrors()).isNull();
  }
}
