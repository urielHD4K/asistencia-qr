package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.QrTokenPayload;
import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.util.AttendanceClassifier;
import com.urielhernandez.asistenciaqr.util.InputValidators;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Implementación de {@link AttendanceService}. */
@Service
public class AttendanceServiceImpl implements AttendanceService {

  static final String NOT_ENROLLED = "La matrícula no está inscrita en este grupo";

  private final RateLimitService rateLimit;
  private final QrTokenSigner signer;
  private final ClassSessionRepository sessions;
  private final EnrollmentRepository enrollments;
  private final AttendanceRepository attendance;
  private final Clock clock;

  /**
   * Crea el servicio.
   *
   * @param rateLimit límite de intentos por IP
   * @param signer verificador del Token_QR
   * @param sessions repositorio de sesiones
   * @param enrollments repositorio de inscripciones
   * @param attendance repositorio de asistencia
   * @param clock reloj
   */
  public AttendanceServiceImpl(
      RateLimitService rateLimit,
      QrTokenSigner signer,
      ClassSessionRepository sessions,
      EnrollmentRepository enrollments,
      AttendanceRepository attendance,
      Clock clock) {
    this.rateLimit = rateLimit;
    this.signer = signer;
    this.sessions = sessions;
    this.enrollments = enrollments;
    this.attendance = attendance;
    this.clock = clock;
  }

  @Override
  public RegistrationResult register(
      String qrToken, String matricula, UUID deviceId, String clientIp) {
    rateLimit.check(clientIp);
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

  private ClassSession openSession(String qrToken, Instant now) {
    QrTokenPayload payload = signer.verify(qrToken, now);
    return sessions
        .find(payload.gid(), Instant.ofEpochSecond(payload.sat()), payload.sid())
        .filter(s -> s.effectiveStatus(now) == SessionStatus.OPEN)
        .orElseThrow(QrTokenExpiredException::new);
  }
}
