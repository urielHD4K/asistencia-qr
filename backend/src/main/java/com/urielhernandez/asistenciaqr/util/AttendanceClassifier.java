package com.urielhernandez.asistenciaqr.util;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Clasifica un registro según el tiempo transcurrido desde el inicio de la sesión. */
public final class AttendanceClassifier {

  private AttendanceClassifier() {}

  /**
   * Clasifica el registro hecho en {@code registeredAt}.
   *
   * @return PRESENT si {@code r - inicio < t}, LATE si {@code t <= r - inicio < d}, vacío si la
   *     sesión ya cerró ({@code r - inicio >= d}) o el registro es anterior al inicio.
   */
  public static Optional<AttendanceStatus> classify(
      Instant startedAt, Duration lateThreshold, Duration sessionDuration, Instant registeredAt) {
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(lateThreshold, "lateThreshold");
    Objects.requireNonNull(sessionDuration, "sessionDuration");
    Objects.requireNonNull(registeredAt, "registeredAt");
    if (registeredAt.isBefore(startedAt)) {
      return Optional.empty();
    }
    Duration elapsed = Duration.between(startedAt, registeredAt);
    if (elapsed.compareTo(sessionDuration) >= 0) {
      return Optional.empty();
    }
    if (elapsed.compareTo(lateThreshold) < 0) {
      return Optional.of(AttendanceStatus.PRESENT);
    }
    return Optional.of(AttendanceStatus.LATE);
  }
}
