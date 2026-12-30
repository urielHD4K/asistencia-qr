package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Fakes en memoria de los repositorios que usa {@link AttendanceServiceImpl}. El de asistencia
 * emula la transacción AP9: ambos Put con {@code attribute_not_exists(PK)} y la misma resolución
 * del conflicto que {@link AttendanceRepository}.
 */
final class InMemoryAttendanceStore {

  final Map<String, ClassSession> sessionsById = new HashMap<>();
  final Map<String, Enrollment> enrollmentsByKey = new HashMap<>();
  final Map<String, AttendanceRecord> records = new LinkedHashMap<>();
  final Map<String, String> deviceLocks = new HashMap<>();

  final ClassSessionRepository sessions;
  final EnrollmentRepository enrollments = new Enrollments();
  final AttendanceRepository attendance = new Attendance();

  InMemoryAttendanceStore(Clock clock) {
    this.sessions = new Sessions(clock);
  }

  void addSession(ClassSession session) {
    sessionsById.put(session.id(), session);
  }

  void enroll(Enrollment enrollment) {
    enrollmentsByKey.put(enrollment.groupId() + "|" + enrollment.matricula(), enrollment);
  }

  private final class Sessions extends ClassSessionRepository {
    Sessions(Clock clock) {
      super(null, null, clock);
    }

    @Override
    public Optional<ClassSession> find(String groupId, Instant startedAt, String sessionId) {
      return Optional.ofNullable(sessionsById.get(sessionId))
          .filter(s -> s.groupId().equals(groupId) && s.startedAt().equals(startedAt));
    }

    @Override
    public int incrementBlockedAttempts(String groupId, Instant startedAt, String sessionId) {
      ClassSession s = find(groupId, startedAt, sessionId).orElseThrow();
      ClassSession updated =
          new ClassSession(
              s.id(),
              s.groupId(),
              s.groupName(),
              s.startedAt(),
              s.durationMinutes(),
              s.lateThresholdMinutes(),
              s.closedAt(),
              s.blockedAttempts() + 1);
      sessionsById.put(s.id(), updated);
      return updated.blockedAttempts();
    }
  }

  private final class Enrollments extends EnrollmentRepository {
    Enrollments() {
      super(null, null);
    }

    @Override
    public Optional<Enrollment> find(String groupId, String matricula) {
      return Optional.ofNullable(enrollmentsByKey.get(groupId + "|" + matricula));
    }
  }

  private final class Attendance extends AttendanceRepository {
    Attendance() {
      super(null, null);
    }

    @Override
    public void register(AttendanceRecord record, UUID deviceId, Instant sessionEndsAt) {
      String recordKey = record.sessionId() + "|" + record.matricula();
      String lockKey = record.sessionId() + "|" + deviceId;
      if (records.containsKey(recordKey)) {
        throw new ConflictException("dup");
      }
      String owner = deviceLocks.get(lockKey);
      if (owner != null) {
        throw owner.equals(record.matricula())
            ? new ConflictException("dup")
            : new DeviceAlreadyUsedException();
      }
      records.put(recordKey, record);
      deviceLocks.put(lockKey, record.matricula());
    }

    @Override
    public Optional<AttendanceRecord> find(String sessionId, String matricula) {
      return Optional.ofNullable(records.get(sessionId + "|" + matricula));
    }
  }
}
