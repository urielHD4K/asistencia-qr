package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.util.QrSigningKey;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AttendanceServiceImplTest {

  private static final Instant START = Instant.parse("2026-12-29T15:00:00Z");
  private static final String GID = "01GROUP";
  private static final String SID = "01SESSION";
  private static final String IP = "10.0.0.1";
  private static final UUID DEVICE = UUID.randomUUID();

  private final RateLimitService rateLimit = mock(RateLimitService.class);
  private final ClassSessionRepository sessions = mock(ClassSessionRepository.class);
  private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
  private final AttendanceRepository attendance = mock(AttendanceRepository.class);
  private final ClassSession session =
      new ClassSession(SID, GID, "Cálculo A", START, 15, 5, null, 0);

  @BeforeEach
  void setUp() {
    when(sessions.find(GID, START, SID)).thenReturn(Optional.of(session));
    when(enrollments.find(GID, "A12345"))
        .thenReturn(Optional.of(new Enrollment(GID, "A12345", "Ana Pérez", null, START)));
  }

  private AttendanceServiceImpl serviceAt(Instant now) {
    Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    QrTokenSigner signer = new QrTokenSigner(new QrSigningKey(new byte[32]), clock);
    return new AttendanceServiceImpl(rateLimit, signer, sessions, enrollments, attendance, clock);
  }

  private static String tokenAt(Instant now) {
    Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    return new QrTokenSigner(new QrSigningKey(new byte[32]), clock).issue(SID, GID, START);
  }

  @Test
  void registersPresentAndNormalizesMatricula() {
    Instant now = START.plusSeconds(60);
    RegistrationResult result = serviceAt(now).register(tokenAt(now), "a12345", DEVICE, IP);

    assertThat(result.studentName()).isEqualTo("Ana Pérez");
    assertThat(result.record().matricula()).isEqualTo("A12345");
    assertThat(result.record().status()).isEqualTo(AttendanceStatus.PRESENT);
    assertThat(result.record().recordedAt()).isEqualTo(now);
    ArgumentCaptor<AttendanceRecord> saved = ArgumentCaptor.forClass(AttendanceRecord.class);
    verify(attendance).register(saved.capture(), any(), any());
    assertThat(saved.getValue()).isEqualTo(result.record());
    verify(attendance).register(result.record(), DEVICE, session.endsAt());
  }

  @Test
  void registersLateAfterThreshold() {
    Instant now = START.plusSeconds(6 * 60);
    RegistrationResult result = serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP);
    assertThat(result.record().status()).isEqualTo(AttendanceStatus.LATE);
  }

  @Test
  void rateLimitStopsBeforeAnythingElse() {
    doThrow(new RateLimitExceededException()).when(rateLimit).check(IP);
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(RateLimitExceededException.class);
    verifyNoInteractions(attendance, enrollments);
  }

  @Test
  void expiredTokenIsGone() {
    Instant now = START.plusSeconds(60);
    String token = tokenAt(now);
    assertThatThrownBy(
            () -> serviceAt(now.plusSeconds(31)).register(token, "A12345", DEVICE, IP))
        .isInstanceOf(QrTokenExpiredException.class);
    verifyNoInteractions(attendance);
  }

  @Test
  void missingSessionIsGone() {
    when(sessions.find(GID, START, SID)).thenReturn(Optional.empty());
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(QrTokenExpiredException.class);
  }

  @Test
  void manuallyClosedSessionIsGone() {
    when(sessions.find(GID, START, SID))
        .thenReturn(
            Optional.of(new ClassSession(SID, GID, "Cálculo A", START, 15, 5, START, 0)));
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(QrTokenExpiredException.class);
  }

  @Test
  void timedOutSessionIsGone() {
    Instant now = START.plusSeconds(15 * 60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(QrTokenExpiredException.class);
  }

  @Test
  void tokenBeforeSessionStartIsGone() {
    Instant now = START.minusSeconds(5);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(QrTokenExpiredException.class);
    verifyNoInteractions(attendance);
  }

  @Test
  void notEnrolledIsNotFound() {
    when(enrollments.find(anyString(), anyString())).thenReturn(Optional.empty());
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "B999", DEVICE, IP))
        .isInstanceOf(ResourceNotFoundException.class);
    verifyNoInteractions(attendance);
  }

  @Test
  void invalidMatriculaIsNotFound() {
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "a-1", DEVICE, IP))
        .isInstanceOf(ResourceNotFoundException.class);
    verifyNoInteractions(enrollments, attendance);
  }

  @Test
  void duplicateRegistrationPropagatesConflict() {
    doThrow(new ConflictException("dup")).when(attendance).register(any(), any(), any());
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(ConflictException.class);
    verify(sessions, never()).incrementBlockedAttempts(any(), any(), any());
  }

  @Test
  void deviceAlreadyUsedIncrementsBlockedAttempts() {
    doThrow(new DeviceAlreadyUsedException()).when(attendance).register(any(), any(), any());
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(DeviceAlreadyUsedException.class);
    verify(sessions).incrementBlockedAttempts(GID, START, SID);
  }

  @Test
  void publicSessionInfoReturnsGroupNameAndEnd() {
    Instant now = START.plusSeconds(60);
    PublicSessionInfo info = serviceAt(now).publicSessionInfo(tokenAt(now));
    assertThat(info.groupName()).isEqualTo("Cálculo A");
    assertThat(info.endsAt()).isEqualTo(session.endsAt());
  }

  @Test
  void publicSessionInfoRejectsClosedSession() {
    Instant now = START.plusSeconds(15 * 60);
    assertThatThrownBy(() -> serviceAt(now).publicSessionInfo(tokenAt(now)))
        .isInstanceOf(QrTokenExpiredException.class);
  }
}
