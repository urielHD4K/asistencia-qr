package com.urielhernandez.asistenciaqr.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Page;
import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.InvalidCursorException;
import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClassSessionRepositoryIntegrationTest extends DynamoDbIntegrationTest {

  private static final String GID = "01GID1";
  private static final Instant T0 = Instant.parse("2026-01-10T15:00:00Z");

  private MutableClock clock;
  private ClassSessionRepository repository;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(T0);
    repository = classSessionRepository(clock);
  }

  @Test
  void startsAndReadsSessionByKeyAndById() {
    ClassSession session = session("01SID1", T0, 10);
    repository.start(session);

    assertThat(repository.find(GID, T0, "01SID1")).contains(session);
    assertThat(repository.findById(GID, "01SID1")).contains(session);
    assertThat(repository.findById(GID, "missing")).isEmpty();
    assertThat(repository.find(GID, T0.plusSeconds(1), "01SID1")).isEmpty();
  }

  @Test
  void secondOpenSessionConflictsUntilFirstExpires() {
    repository.start(session("01SID1", T0, 10));

    clock.set(T0.plus(Duration.ofMinutes(5)));
    assertThatThrownBy(() -> repository.start(session("01SID2", clock.instant(), 10)))
        .isInstanceOf(ConflictException.class);
    assertThat(repository.findById(GID, "01SID2")).isEmpty();

    clock.set(T0.plus(Duration.ofMinutes(10)).plusSeconds(1));
    ClassSession next = session("01SID3", clock.instant(), 10);
    repository.start(next);
    assertThat(repository.findById(GID, "01SID3")).contains(next);
  }

  @Test
  void closeSetsClosedAtReleasesLockAndRejectsSecondClose() {
    ClassSession session = session("01SID1", T0, 10);
    repository.start(session);
    Instant closedAt = T0.plusSeconds(60);

    ClassSession closed = repository.close(session, closedAt);

    assertThat(closed.closedAt()).isEqualTo(closedAt);
    assertThat(closed.effectiveStatus(closedAt)).isEqualTo(SessionStatus.CLOSED);
    assertThat(repository.find(GID, T0, "01SID1")).contains(closed);
    assertThatThrownBy(() -> repository.close(session, closedAt.plusSeconds(1)))
        .isInstanceOf(ConflictException.class);

    clock.set(closedAt);
    repository.start(session("01SID2", closedAt, 10));
  }

  @Test
  void incrementsBlockedAttemptsAtomically() {
    repository.start(session("01SID1", T0, 10));

    assertThat(repository.incrementBlockedAttempts(GID, T0, "01SID1")).isEqualTo(1);
    assertThat(repository.incrementBlockedAttempts(GID, T0, "01SID1")).isEqualTo(2);
    assertThat(repository.find(GID, T0, "01SID1").orElseThrow().blockedAttempts()).isEqualTo(2);
    assertThatThrownBy(() -> repository.incrementBlockedAttempts(GID, T0, "missing"))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void paginatesTwentyFiveSessionsInTwoPagesNewestFirst() {
    List<ClassSession> all = new ArrayList<>();
    for (int i = 0; i < 25; i++) {
      Instant start = T0.plus(Duration.ofHours(i));
      clock.set(start);
      ClassSession s = session(String.format("01SID%02d", i), start, 1);
      repository.start(s);
      all.add(0, s);
    }

    Page<ClassSession> first = repository.history(GID, null);
    assertThat(first.items()).containsExactlyElementsOf(all.subList(0, 20));
    assertThat(first.nextCursor()).isNotNull();

    Page<ClassSession> second = repository.history(GID, first.nextCursor());
    assertThat(second.items()).containsExactlyElementsOf(all.subList(20, 25));
    assertThat(second.nextCursor()).isNull();

    Set<String> ids = new HashSet<>();
    first.items().forEach(s -> ids.add(s.id()));
    second.items().forEach(s -> ids.add(s.id()));
    assertThat(ids).hasSize(25);
  }

  @Test
  void rejectsInvalidOrForeignCursor() {
    String foreign =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                "{\"PK\":\"GROUP#other\",\"SK\":\"SESSION#x\"}".getBytes(StandardCharsets.UTF_8));

    assertThatThrownBy(() -> repository.history(GID, "%%%"))
        .isInstanceOf(InvalidCursorException.class);
    assertThatThrownBy(() -> repository.history(GID, "bm90LWpzb24"))
        .isInstanceOf(InvalidCursorException.class);
    assertThatThrownBy(() -> repository.history(GID, foreign))
        .isInstanceOf(InvalidCursorException.class);
  }

  @Test
  void findsOnlyClosedSessionsInsideRange() {
    ClassSession before = session("01SIDA", T0, 10);
    ClassSession inside = session("01SIDB", T0.plus(Duration.ofDays(1)), 10);
    ClassSession open = session("01SIDC", T0.plus(Duration.ofDays(2)), 10);
    for (ClassSession s : List.of(before, inside, open)) {
      clock.set(s.startedAt());
      repository.start(s);
    }
    clock.set(open.startedAt().plusSeconds(60));

    List<ClassSession> result =
        repository.findClosedInRange(
            GID, T0.plus(Duration.ofHours(1)), T0.plus(Duration.ofDays(3)));

    assertThat(result).containsExactly(inside);
  }

  private static ClassSession session(String sid, Instant startedAt, int duration) {
    return new ClassSession(sid, GID, "Cálculo I", startedAt, duration, 0, null, 0);
  }

  /** Reloj ajustable para simular el paso del tiempo. */
  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void set(Instant instant) {
      this.now = instant;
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
