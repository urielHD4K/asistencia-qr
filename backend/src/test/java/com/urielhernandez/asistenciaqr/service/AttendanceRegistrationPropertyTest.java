package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.util.AttendanceClassifier;
import com.urielhernandez.asistenciaqr.util.QrSigningKey;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

/**
 * Propiedades del registro de asistencia con repositorios en memoria.
 *
 * <p>Property 9: <b>Validates: Requirements 6.7</b>. Property 18: <b>Validates: Requirements 6.13,
 * 6.15, 7.1</b>.
 */
class AttendanceRegistrationPropertyTest {

  private static final Instant START = Instant.parse("2026-12-29T15:00:00Z");
  private static final String GID = "01GROUP";
  private static final int DURATION_MIN = 30;
  private static final int LATE_MIN = 5;
  private static final int POOL = 4;
  private static final UUID[] DEVICES = {
    UUID.fromString("11111111-1111-4111-8111-111111111111"),
    UUID.fromString("22222222-2222-4222-8222-222222222222"),
    UUID.fromString("33333333-3333-4333-8333-333333333333"),
    UUID.fromString("44444444-4444-4444-8444-444444444444")
  };

  private static final QrSigningKey KEY = new QrSigningKey(new byte[32]);

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 9: Registro único por alumno y sesión")
  void onlyFirstAttemptIsRecorded(
      @ForAll @Size(min = 1, max = 15) List<@IntRange(min = 0, max = 1700) Integer> offsets) {
    List<Integer> times = offsets.stream().sorted().toList();
    MutableClock clock = new MutableClock(START);
    InMemoryAttendanceStore store = new InMemoryAttendanceStore(clock);
    store.addSession(session("S1"));
    store.enroll(new Enrollment(GID, "A0001", "Ana", null, START));
    AttendanceService service = service(store, clock);

    for (int i = 0; i < times.size(); i++) {
      clock.now = START.plusSeconds(times.get(i));
      String token = signer(clock).issue("S1", GID, START);
      UUID device = UUID.randomUUID();
      if (i == 0) {
        service.register(token, "a0001", device, "ip");
      } else {
        assertThatThrownBy(() -> service.register(token, "A0001", device, "ip"))
            .isInstanceOf(ConflictException.class);
      }
    }

    assertThat(store.records).hasSize(1);
    AttendanceRecord record = store.records.values().iterator().next();
    Instant first = START.plusSeconds(times.get(0));
    assertThat(record.recordedAt()).isEqualTo(first);
    assertThat(record.status())
        .isEqualTo(
            AttendanceClassifier.classify(
                    START, Duration.ofMinutes(LATE_MIN), Duration.ofMinutes(DURATION_MIN), first)
                .orElseThrow());
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 18: Una matrícula por dispositivo y sesión")
  void oneMatriculaPerDevicePerSession(@ForAll("attempts") List<int[]> attempts) {
    MutableClock clock = new MutableClock(START.plusSeconds(60));
    InMemoryAttendanceStore store = new InMemoryAttendanceStore(clock);
    store.addSession(session("S1"));
    store.addSession(session("S2"));
    for (int m = 0; m < POOL; m++) {
      store.enroll(new Enrollment(GID, matricula(m), "Alumno " + m, null, START));
    }
    AttendanceService service = service(store, clock);

    List<String> first = run(service, clock, store, "S1", attempts);
    List<String> second = run(service, clock, store, "S2", attempts);

    assertThat(second).isEqualTo(first);
  }

  private static List<String> run(
      AttendanceService service,
      MutableClock clock,
      InMemoryAttendanceStore store,
      String sid,
      List<int[]> attempts) {
    String token = signer(clock).issue(sid, GID, START);
    List<String> outcomes = new ArrayList<>();
    Map<Integer, Integer> acceptedByDevice = new HashMap<>();
    Set<Integer> acceptedMatriculas = new HashSet<>();
    int deviceRejections = 0;
    for (int[] attempt : attempts) {
      int d = attempt[0];
      int m = attempt[1];
      try {
        service.register(token, matricula(m), DEVICES[d], "ip");
        assertThat(acceptedByDevice).doesNotContainKey(d);
        assertThat(acceptedMatriculas.add(m)).isTrue();
        acceptedByDevice.put(d, m);
        outcomes.add("OK");
      } catch (DeviceAlreadyUsedException e) {
        assertThat(acceptedByDevice.get(d)).isNotNull().isNotEqualTo(m);
        deviceRejections++;
        outcomes.add("DEVICE");
      } catch (ConflictException e) {
        assertThat(
                acceptedMatriculas.contains(m)
                    || Integer.valueOf(m).equals(acceptedByDevice.get(d)))
            .isTrue();
        outcomes.add("CONFLICT");
      }
    }
    List<AttendanceRecord> records =
        store.records.values().stream().filter(r -> r.sessionId().equals(sid)).toList();
    assertThat(records).hasSize(acceptedMatriculas.size());
    assertThat(records.stream().map(AttendanceRecord::matricula).distinct().count())
        .isEqualTo(records.size());
    assertThat(store.sessionsById.get(sid).blockedAttempts()).isEqualTo(deviceRejections);
    return outcomes;
  }

  @Provide
  Arbitrary<List<int[]>> attempts() {
    Arbitrary<Integer> index = Arbitraries.integers().between(0, POOL - 1);
    return Combinators.combine(index, index)
        .as((d, m) -> new int[] {d, m})
        .list()
        .ofMinSize(1)
        .ofMaxSize(20);
  }

  private static String matricula(int m) {
    return "A000" + m;
  }

  private static ClassSession session(String sid) {
    return new ClassSession(sid, GID, "Grupo", START, DURATION_MIN, LATE_MIN, null, 0);
  }

  private static QrTokenSigner signer(Clock clock) {
    return new QrTokenSigner(KEY, clock);
  }

  private static AttendanceService service(InMemoryAttendanceStore store, Clock clock) {
    return new AttendanceServiceImpl(
        (ip, device) -> {},
        signer(clock),
        store.sessions,
        store.enrollments,
        store.attendance,
        clock,
        org.mockito.Mockito.mock(com.urielhernandez.asistenciaqr.repository.GroupRepository.class));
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
