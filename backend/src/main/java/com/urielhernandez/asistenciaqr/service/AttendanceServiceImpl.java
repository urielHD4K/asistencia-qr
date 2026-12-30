package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.QrTokenPayload;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.AttendanceCalculator;
import com.urielhernandez.asistenciaqr.util.AttendanceClassifier;
import com.urielhernandez.asistenciaqr.util.InputValidators;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Implementación de {@link AttendanceService}. */
@Service
public class AttendanceServiceImpl implements AttendanceService {

  static final String NOT_ENROLLED = "La matrícula no está inscrita en este grupo";

  static final String GROUP_NOT_FOUND = "Grupo no encontrado";
  static final String SESSION_NOT_FOUND = "Sesión no encontrada";
  static final String STUDENT_NOT_FOUND = "Alumno no inscrito en el grupo";
  private final RateLimitService rateLimit;
  private final GroupRepository groups;
  private final QrTokenSigner signer;
  private final ClassSessionRepository sessions;
  private final EnrollmentRepository enrollments;
  private final AttendanceRepository attendance;
  private final Clock clock;

  /**
   * Crea el servicio.
   *
   * @param rateLimit límite de intentos por dispositivo e IP
   * @param signer verificador del Token_QR
   * @param sessions repositorio de sesiones
   * @param enrollments repositorio de inscripciones
   * @param attendance repositorio de asistencia
   * @param clock reloj
   * @param groups repositorio de grupos, para verificar el dueño
   */
  public AttendanceServiceImpl(
      RateLimitService rateLimit,
      QrTokenSigner signer,
      ClassSessionRepository sessions,
      EnrollmentRepository enrollments,
      AttendanceRepository attendance,
      Clock clock,
      GroupRepository groups) {
    this.rateLimit = rateLimit;
    this.groups = groups;
    this.signer = signer;
    this.sessions = sessions;
    this.enrollments = enrollments;
    this.attendance = attendance;
    this.clock = clock;
  }

  @Override
  public RegistrationResult register(
      String qrToken, String matricula, UUID deviceId, String clientIp) {
    rateLimit.check(clientIp, deviceId);
    Instant now = clock.instant();
    ClassSession session = openSession(qrToken, now);
    if (!InputValidators.isValidMatricula(matricula)) {
      throw new ResourceNotFoundException(NOT_ENROLLED);
    }
    String normalized = InputValidators.normalizeMatricula(matricula);
    Enrollment enrollment =
        enrollments
            .find(session.groupId(), normalized)
            .orElseThrow(() -> new ResourceNotFoundException(NOT_ENROLLED));
    AttendanceStatus status =
        AttendanceClassifier.classify(
                session.startedAt(),
                Duration.ofMinutes(session.lateThresholdMinutes()),
                Duration.ofMinutes(session.durationMinutes()),
                now)
            .orElseThrow(QrTokenExpiredException::new);
    AttendanceRecord saved =
        new AttendanceRecord(
            session.id(),
            session.groupId(),
            normalized,
            session.startedAt(),
            status,
            now,
            false,
            now);
    try {
      attendance.register(saved, deviceId, session.endsAt());
    } catch (DeviceAlreadyUsedException e) {
      sessions.incrementBlockedAttempts(session.groupId(), session.startedAt(), session.id());
      throw e;
    }
    return new RegistrationResult(saved, enrollment.name());
  }

  @Override
  public PublicSessionInfo publicSessionInfo(String qrToken) {
    ClassSession session = openSession(qrToken, clock.instant());
    return new PublicSessionInfo(session.groupName(), session.endsAt());
  }

  @Override
  public SessionAttendance listBySession(String teacherId, String groupId, String sessionId) {
    ClassSession session = ownedSession(teacherId, groupId, sessionId);
    List<SessionAttendanceEntry> entries =
        AttendanceCalculator.deriveSessionAttendance(
            enrollments.findByGroup(groupId),
            session,
            attendance.findBySession(sessionId),
            clock.instant());
    return new SessionAttendance(session, entries, session.blockedAttempts());
  }

  @Override
  public SessionAttendanceEntry correct(
      String teacherId,
      String groupId,
      String sessionId,
      String matricula,
      AttendanceStatus status) {
    ClassSession session = ownedSession(teacherId, groupId, sessionId);
    if (!InputValidators.isValidMatricula(matricula)) {
      throw new ResourceNotFoundException(STUDENT_NOT_FOUND);
    }
    String normalized = InputValidators.normalizeMatricula(matricula);
    Enrollment enrollment =
        enrollments
            .find(groupId, normalized)
            .orElseThrow(() -> new ResourceNotFoundException(STUDENT_NOT_FOUND));
    AttendanceRecord saved =
        attendance.updateStatus(
            sessionId, groupId, session.startedAt(), normalized, status, clock.instant());
    return new SessionAttendanceEntry(
        saved.matricula(), enrollment.name(), saved.status(), saved.recordedAt(), saved.manual());
  }

  private ClassSession ownedSession(String teacherId, String groupId, String sessionId) {
    groups
        .findById(teacherId, groupId)
        .orElseThrow(() -> new ResourceNotFoundException(GROUP_NOT_FOUND));
    return sessions
        .findById(groupId, sessionId)
        .orElseThrow(() -> new ResourceNotFoundException(SESSION_NOT_FOUND));
  }

  private ClassSession openSession(String qrToken, Instant now) {
    QrTokenPayload payload = signer.verify(qrToken, now);
    return sessions
        .find(payload.gid(), Instant.ofEpochSecond(payload.sat()), payload.sid())
        .filter(s -> s.effectiveStatus(now) == SessionStatus.OPEN)
        .orElseThrow(QrTokenExpiredException::new);
  }
}
