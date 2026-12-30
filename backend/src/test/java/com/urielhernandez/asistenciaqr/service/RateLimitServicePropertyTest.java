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
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

/**
 * Property 10: Límite de intentos por IP.
 *
 * <p><b>Validates: Requirements 6.9</b>
 */
class RateLimitServicePropertyTest {

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 10: Límite de intentos por IP")
  void allowsFirstTenPerMinuteThenResets(
      @ForAll @IntRange(min = 1, max = 30) int attempts,
      @ForAll @IntRange(min = 1, max = 30) int nextMinuteAttempts,
      @ForAll @LongRange(min = 0, max = 4_000_000_000L) long minute,
      @ForAll @IntRange(min = 0, max = 59) int secondInMinute) {
    MutableClock clock = new MutableClock(Instant.ofEpochSecond(minute * 60 + secondInMinute));
    RateLimitService service = new RateLimitServiceImpl(new InMemoryRepository(), clock, 10);

    assertThat(run(service, attempts)).isEqualTo(Math.min(attempts, 10));

    clock.now = Instant.ofEpochSecond((minute + 1) * 60);
    assertThat(run(service, nextMinuteAttempts)).isEqualTo(Math.min(nextMinuteAttempts, 10));
  }

  private static int run(RateLimitService service, int attempts) {
    int allowed = 0;
    for (int i = 0; i < attempts; i++) {
      try {
        service.check("192.168.1.7");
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
    public long increment(String ipHash, long epochMinute) {
      return counts.merge(ipHash + "#" + epochMinute, 1L, Long::sum);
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
