package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.repository.RateLimitRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

/**
 * Property 10: Límite de intentos por dispositivo e IP.
 *
 * <p><b>Validates: Requirements 6.9</b>
 */
class RateLimitServicePropertyTest {
  private static final String IP = "192.168.1.7";

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 10: Límite de intentos por dispositivo e IP")
  void perDeviceAllowsFirstTenThenResets(
      @ForAll @IntRange(min = 1, max = 30) int attempts,
      @ForAll @IntRange(min = 1, max = 30) int nextMinuteAttempts,
      @ForAll @LongRange(min = 0, max = 4_000_000_000L) long minute,
      @ForAll @IntRange(min = 0, max = 59) int secondInMinute) {
    MutableClock clock = new MutableClock(Instant.ofEpochSecond(minute * 60 + secondInMinute));
    RateLimitService service = new RateLimitServiceImpl(new InMemoryRepository(), clock, 10, 300);
    UUID device = UUID.randomUUID();

    assertThat(run(service, attempts, i -> device)).isEqualTo(Math.min(attempts, 10));

    clock.now = Instant.ofEpochSecond((minute + 1) * 60);
    assertThat(run(service, nextMinuteAttempts, i -> device))
        .isEqualTo(Math.min(nextMinuteAttempts, 10));
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 10: Límite de intentos por dispositivo e IP (IP)")
  void perIpAllowsFirstThreeHundredThenResets(
      @ForAll @IntRange(min = 1, max = 400) int attempts,
      @ForAll @IntRange(min = 1, max = 400) int nextMinuteAttempts,
      @ForAll @LongRange(min = 0, max = 4_000_000_000L) long minute,
      @ForAll @IntRange(min = 0, max = 59) int secondInMinute) {
    MutableClock clock = new MutableClock(Instant.ofEpochSecond(minute * 60 + secondInMinute));
    RateLimitService service = new RateLimitServiceImpl(new InMemoryRepository(), clock, 10, 300);

    assertThat(run(service, attempts, i -> UUID.randomUUID())).isEqualTo(Math.min(attempts, 300));

    clock.now = Instant.ofEpochSecond((minute + 1) * 60);
    assertThat(run(service, nextMinuteAttempts, i -> UUID.randomUUID()))
        .isEqualTo(Math.min(nextMinuteAttempts, 300));
  }

  private static int run(RateLimitService service, int attempts, IntFunction<UUID> devices) {
    int allowed = 0;
    for (int i = 0; i < attempts; i++) {
      try {
        service.check(IP, devices.apply(i));
        allowed++;
      } catch (RateLimitExceededException e) {
        assertThat(i).isGreaterThanOrEqualTo(10);
      }
    }
    return allowed;
  }

  /** Repositorio en memoria que emula {@code ADD count :1}. */
  private static final class InMemoryRepository extends RateLimitRepository {
    private final Map<String, Long> counts = new HashMap<>();

    InMemoryRepository() {
      super(null, "memory");
    }

    @Override
    public long increment(String subject, long epochMinute) {
      return counts.merge(subject + "#" + epochMinute, 1L, Long::sum);
    }
  }

  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
