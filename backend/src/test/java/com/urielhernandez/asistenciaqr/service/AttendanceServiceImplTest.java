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
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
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
    return new AttendanceServiceImpl(
        rateLimit, signer, sessions, enrollments, attendance, clock, groups);
  }

  private static final String TEACHER = "teacher-1";
  private final GroupRepository groups = mock(GroupRepository.class);

  private void ownedGroupAndSession() {
    when(groups.findById(TEACHER, GID))
        .thenReturn(Optional.of(mock(com.urielhernandez.asistenciaqr.domain.Group.class)));
    when(sessions.findById(GID, SID)).thenReturn(Optional.of(session));
  }

  @Test
  void listBySessionDerivesAbsencesAfterClose() {
    ownedGroupAndSession();
    when(enrollments.findByGroup(GID))
        .thenReturn(
            java.util.List.of(
                new Enrollment(GID, "A12345", "Ana Pérez", null, START.minusSeconds(60)),
                new Enrollment(GID, "B22222", "Beto Ruiz", null, START.minusSeconds(60))));
    AttendanceRecord ana =
        new AttendanceRecord(
            SID, GID, "A12345", START, AttendanceStatus.LATE, START.plusSeconds(400), false, null);
    when(attendance.findBySession(SID)).thenReturn(java.util.List.of(ana));

    SessionAttendance result = serviceAt(START.plusSeconds(3600)).listBySession(TEACHER, GID, SID);

    assertThat(result.session()).isEqualTo(session);
    assertThat(result.blockedAttempts()).isZero();
    assertThat(result.entries())
        .extracting(e -> e.matricula() + ":" + e.status())
        .containsExactly("A12345:LATE", "B22222:ABSENT");
  }

  @Test
  void listBySessionRejectsForeignGroupAndMissingSession() {
    when(groups.findById(TEACHER, GID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> serviceAt(START).listBySession(TEACHER, GID, SID))
        .isInstanceOf(ResourceNotFoundException.class);

    when(groups.findById(TEACHER, GID))
        .thenReturn(Optional.of(mock(com.urielhernandez.asistenciaqr.domain.Group.class)));
    when(sessions.findById(GID, SID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> serviceAt(START).listBySession(TEACHER, GID, SID))
        .isInstanceOf(ResourceNotFoundException.class);
    verifyNoInteractions(attendance);
  }

  @Test
  void correctUpdatesStatusAsManual() {
    ownedGroupAndSession();
    Instant now = START.plusSeconds(7200);
    AttendanceRecord saved =
        new AttendanceRecord(SID, GID, "A12345", START, AttendanceStatus.EXCUSED, now, true, now);
    when(attendance.updateStatus(SID, GID, START, "A12345", AttendanceStatus.EXCUSED, now))
        .thenReturn(saved);

    SessionAttendanceEntry result =
        serviceAt(now).correct(TEACHER, GID, SID, "a12345", AttendanceStatus.EXCUSED);

    assertThat(result)
        .isEqualTo(
            new SessionAttendanceEntry("A12345", "Ana Pérez", AttendanceStatus.EXCUSED, now, true));
  }

  @Test
  void correctRejectsUnknownStudent() {
    ownedGroupAndSession();
    when(enrollments.find(GID, "Z99999")).thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> serviceAt(START).correct(TEACHER, GID, SID, "Z99999", AttendanceStatus.PRESENT))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(
            () -> serviceAt(START).correct(TEACHER, GID, SID, "!!", AttendanceStatus.PRESENT))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(attendance, never())
        .updateStatus(anyString(), anyString(), any(), anyString(), any(), any());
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
    doThrow(new RateLimitExceededException()).when(rateLimit).check(IP, DEVICE);
    Instant now = START.plusSeconds(60);
    assertThatThrownBy(() -> serviceAt(now).register(tokenAt(now), "A12345", DEVICE, IP))
        .isInstanceOf(RateLimitExceededException.class);
    verifyNoInteractions(attendance, enrollments);
  }

  @Test
  void expiredTokenIsGone() {
    Instant now = START.plusSeconds(60);
    String token = tokenAt(now);
    assertThatThrownBy(() -> serviceAt(now.plusSeconds(31)).register(token, "A12345", DEVICE, IP))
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
        .thenReturn(Optional.of(new ClassSession(SID, GID, "Cálculo A", START, 15, 5, START, 0)));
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
