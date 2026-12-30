package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.Keys;
import com.urielhernandez.asistenciaqr.repository.item.DeviceLockItem;
import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import com.urielhernandez.asistenciaqr.util.QrSigningKey;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TimeToLiveStatus;

/**
 * Registro de asistencia concurrente contra DynamoDB Local. El cliente de prueba usa {@code
 * UrlConnectionHttpClient}, que no tiene el límite de 50 conexiones del pool de Apache, así que 100
 * hilos llegan realmente en paralelo. Todos los hilos comparten la misma IP, como un salón detrás
 * de NAT; el límite por dispositivo es el que distingue a cada alumno.
 */
class AttendanceConcurrencyIntegrationTest extends DynamoDbIntegrationTest {
  private static final String GID = "01JGROUPCONCURRENCY0000000";
  private static final String SID = "01JSESSIONCONCURRENCY00000";
  private static final Instant START = Instant.parse("2026-03-02T15:00:00Z");
  private static final int DURATION_MINUTES = 15;
  private static final String CLASSROOM_IP = "189.203.10.1";

  private AttendanceService service;
  private ClassSessionRepository sessions;
  private AttendanceRepository attendance;
  private String token;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(START.plusSeconds(60), ZoneOffset.UTC);
    final QrTokenSigner signer = new QrTokenSigner(new QrSigningKey(new byte[32]), clock);
    sessions = classSessionRepository(clock);
    attendance = attendanceRepository();
    sessions.start(new ClassSession(SID, GID, "Redes I", START, DURATION_MINUTES, 5, null, 0));
    service =
        new AttendanceServiceImpl(
            new RateLimitServiceImpl(rateLimitRepository(), clock, 10, 300),
            signer,
            sessions,
            enrollmentRepository(),
            attendance,
            clock,
            groupRepository());
    token = signer.issue(SID, GID, START);
  }

  @Test
  void sameMatriculaFromManyDevicesRegistersOnce() throws Exception {
    enroll(1);
    Outcome outcome = race(100, i -> () -> register(matricula(0), UUID.randomUUID(), i));
    assertThat(outcome.successes).isEqualTo(1);
    assertThat(outcome.conflicts).isEqualTo(99);
    assertThat(outcome.others).isEmpty();
    assertThat(attendance.countBySession(SID)).isEqualTo(1);
  }

  @Test
  void sameDeviceWithManyMatriculasRegistersOnce() throws Exception {
    enroll(10);
    UUID device = UUID.randomUUID();
    Outcome outcome = race(10, i -> () -> register(matricula(i), device, i));
    assertThat(outcome.successes).isEqualTo(1);
    assertThat(outcome.deviceUsed + outcome.conflicts).isEqualTo(9);
    assertThat(outcome.others).isEmpty();
    assertThat(attendance.countBySession(SID)).isEqualTo(1);
    assertThat(sessions.find(GID, START, SID).orElseThrow().blockedAttempts())
        .isEqualTo(outcome.deviceUsed);
  }

  @Test
  void hundredStudentsBehindOneIpAllRegister() throws Exception {
    enroll(100);
    Outcome outcome = race(100, i -> () -> register(matricula(i), UUID.randomUUID(), i));
    assertThat(outcome.successes).isEqualTo(100);
    assertThat(outcome.others).isEmpty();
    assertThat(attendance.countBySession(SID)).isEqualTo(100);
  }

  @Test
  void deviceLockExpiresOneDayAfterSessionEndWithTtlEnabled() {
    enroll(1);
    UUID device = UUID.randomUUID();
    register(matricula(0), device, 0);
    Map<String, AttributeValue> lock =
        scanAll().stream()
            .filter(item -> item.get("SK").s().equals(Keys.device(DeviceLockItem.hash(device))))
            .findFirst()
            .orElseThrow();
    long expected = START.plusSeconds(DURATION_MINUTES * 60L + 86_400).getEpochSecond();
    assertThat(lock.get("expiresAt").n()).isEqualTo(String.valueOf(expected));
    var ttl = DYNAMO_CLIENT.describeTimeToLive(r -> r.tableName(tableName)).timeToLiveDescription();
    assertThat(ttl.attributeName()).isEqualTo("expiresAt");
    assertThat(ttl.timeToLiveStatus()).isEqualTo(TimeToLiveStatus.ENABLED);
  }

  private Void register(String matricula, UUID device, int thread) {
    service.register(token, matricula, device, CLASSROOM_IP);
    return null;
  }

  private void enroll(int count) {
    List<Student> students = new ArrayList<>();
    List<Enrollment> enrollments = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      students.add(new Student(matricula(i), "Alumno " + i, null, false));
      enrollments.add(new Enrollment(GID, matricula(i), "Alumno " + i, null, START));
    }
    enrollmentRepository().enrollAll(students, enrollments);
  }

  private static String matricula(int i) {
    return String.format("A%05d", i);
  }

  private static Outcome race(int threads, TaskFactory factory) throws InterruptedException {
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch go = new CountDownLatch(1);
    List<Future<Void>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      Callable<Void> task = factory.create(i);
      futures.add(
          pool.submit(
              () -> {
                ready.countDown();
                go.await();
                return task.call();
              }));
    }
    ready.await();
    go.countDown();
    Outcome outcome = new Outcome();
    for (Future<Void> future : futures) {
      try {
        future.get(60, TimeUnit.SECONDS);
        outcome.successes++;
      } catch (ExecutionException e) {
        if (e.getCause() instanceof DeviceAlreadyUsedException) {
          outcome.deviceUsed++;
        } else if (e.getCause() instanceof ConflictException) {
          outcome.conflicts++;
        } else {
          outcome.others.add(e.getCause());
        }
      } catch (java.util.concurrent.TimeoutException e) {
        outcome.others.add(e);
      }
    }
    pool.shutdownNow();
    return outcome;
  }

  @FunctionalInterface
  private interface TaskFactory {
    Callable<Void> create(int thread);
  }

  private static final class Outcome {
    private int successes;
    private int conflicts;
    private int deviceUsed;
    private final List<Throwable> others = new ArrayList<>();
  }
}
