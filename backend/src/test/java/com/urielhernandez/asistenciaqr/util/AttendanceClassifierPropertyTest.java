package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

class AttendanceClassifierPropertyTest {

  /** Propiedad 3. **Validates: Requirements 5.7, 6.2, 6.3, 6.5** */
  @Property(tries = 200)
  @Label("Feature: asistencia-qr, Property 3: Clasificación de asistencia por tiempo transcurrido")
  void classifiesByElapsedTime(
      @ForAll @LongRange(min = 0, max = 4_102_444_800L) long startEpoch,
      @ForAll @IntRange(min = 1, max = 30) int durationMin,
      @ForAll @IntRange(min = 0, max = 29) int thresholdRaw,
      @ForAll @LongRange(min = -3_600_000L, max = 3_600_000L) long offsetMillis) {
    int thresholdMin = thresholdRaw % durationMin;
    Instant start = Instant.ofEpochSecond(startEpoch);
    Duration t = Duration.ofMinutes(thresholdMin);
    Duration d = Duration.ofMinutes(durationMin);
    Instant r = start.plusMillis(offsetMillis);

    Optional<AttendanceStatus> result = AttendanceClassifier.classify(start, t, d, r);

    if (offsetMillis < 0 || offsetMillis >= d.toMillis()) {
      assertThat(result).isEmpty();
    } else if (offsetMillis < t.toMillis()) {
      assertThat(result).contains(AttendanceStatus.PRESENT);
    } else {
      assertThat(result).contains(AttendanceStatus.LATE);
    }
  }
}
