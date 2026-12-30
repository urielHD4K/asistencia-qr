package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AttendanceClassifierTest {

  private static final Instant START = Instant.parse("2026-01-10T15:00:00Z");
  private static final Duration T = Duration.ofMinutes(3);
  private static final Duration D = Duration.ofMinutes(5);

  @Test
  void boundaries() {
    assertThat(AttendanceClassifier.classify(START, T, D, START))
        .contains(AttendanceStatus.PRESENT);
    assertThat(AttendanceClassifier.classify(START, T, D, START.plus(T).minusMillis(1)))
        .contains(AttendanceStatus.PRESENT);
    assertThat(AttendanceClassifier.classify(START, T, D, START.plus(T)))
        .contains(AttendanceStatus.LATE);
    assertThat(AttendanceClassifier.classify(START, T, D, START.plus(D))).isEmpty();
    assertThat(AttendanceClassifier.classify(START, T, D, START.minusSeconds(1))).isEmpty();
  }

  @Test
  void zeroThresholdMeansLateFromStart() {
    assertThat(AttendanceClassifier.classify(START, Duration.ZERO, D, START))
        .contains(AttendanceStatus.LATE);
  }

  @Test
  void statusLabels() {
    assertThat(AttendanceStatus.LATE.label()).isEqualTo("RETARDO");
    assertThat(AttendanceStatus.fromLabel("justificado")).isEqualTo(AttendanceStatus.EXCUSED);
  }
}
