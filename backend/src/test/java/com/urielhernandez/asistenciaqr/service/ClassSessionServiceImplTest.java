package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.Page;
import com.urielhernandez.asistenciaqr.domain.QrTokenPayload;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import com.urielhernandez.asistenciaqr.util.QrImageGenerator;
import com.urielhernandez.asistenciaqr.util.QrSigningKey;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClassSessionServiceImplTest {

  private static final Instant NOW = Instant.parse("2026-01-10T15:00:00.750Z");
  private static final Instant START = Instant.parse("2026-01-10T15:00:00Z");
  private static final Group GROUP =
      new Group("G1", "t1", "Grupo A", "Redes", "2026-1", Instant.parse("2025-12-01T00:00:00Z"));
  private static final ClassSession OPEN =
      new ClassSession("S1", "G1", "Grupo A", START, 5, 3, null, 2);

  @Mock private GroupRepository groups;
  @Mock private ClassSessionRepository sessions;
  @Mock private AttendanceRepository attendance;
  @Mock private QrImageGenerator images;
  @Mock private IdGenerator ids;

  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final QrTokenSigner signer = new QrTokenSigner(new QrSigningKey(new byte[32]), clock);
  private ClassSessionServiceImpl service;

  @BeforeEach
  void setUp() {
    service = newService(clock, "http://localhost:5173/");
  }

  private ClassSessionServiceImpl newService(Clock c, String baseUrl) {
    return new ClassSessionServiceImpl(
        groups, sessions, attendance, signer, images, ids, c, baseUrl);
  }

  @Test
  void startAppliesDefaultsTruncatesStartAndStoresGroupName() {
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(ids.newId()).thenReturn("S9");

    ClassSession s = service.start("t1", "G1", new StartSessionCommand(null, null));

    assertThat(s).isEqualTo(new ClassSession("S9", "G1", "Grupo A", START, 5, 3, null, 0));
    verify(sessions).start(s);
  }

  @Test
  void startUsesGivenParameters() {
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(ids.newId()).thenReturn("S9");

    ClassSession s = service.start("t1", "G1", new StartSessionCommand(10, 0));

    assertThat(s.durationMinutes()).isEqualTo(10);
    assertThat(s.lateThresholdMinutes()).isZero();
  }

  @Test
  void startOnForeignGroupIsNotFound() {
    when(groups.findById("t2", "G1")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.start("t2", "G1", new StartSessionCommand(null, null)))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(sessions, never()).start(any());
  }

  @Test
  void startPropagatesConflictWhenAnotherSessionIsOpen() {
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(ids.newId()).thenReturn("S9");
    doThrow(new ConflictException("abierta")).when(sessions).start(any());

    assertThatThrownBy(() -> service.start("t1", "G1", new StartSessionCommand(null, null)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void closeOpenSessionDelegatesToRepository() {
    ClassSession closed = new ClassSession("S1", "G1", "Grupo A", START, 5, 3, NOW, 2);
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(sessions.findById("G1", "S1")).thenReturn(Optional.of(OPEN));
    when(sessions.close(OPEN, NOW)).thenReturn(closed);

    assertThat(service.close("t1", "G1", "S1")).isEqualTo(closed);
  }

  @Test
  void closeMissingSessionIsNotFound() {
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(sessions.findById("G1", "S1")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.close("t1", "G1", "S1"))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void closeAfterTimeoutIsConflict() {
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(sessions.findById("G1", "S1")).thenReturn(Optional.of(OPEN));
    ClassSessionServiceImpl late =
        newService(Clock.fixed(START.plusSeconds(300), ZoneOffset.UTC), "http://x");

    assertThatThrownBy(() -> late.close("t1", "G1", "S1")).isInstanceOf(ConflictException.class);
    verify(sessions, never()).close(any(), any());
  }

  @Test
  void issueQrSignsTokenBuildsUrlAndCounts() {
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(sessions.findById("G1", "S1")).thenReturn(Optional.of(OPEN));
    when(attendance.countBySession("S1")).thenReturn(7);
    when(images.toPngBase64(any(), eq(ClassSessionServiceImpl.QR_SIZE_PX))).thenReturn("PNG");

    QrTicket ticket = service.issueQr("t1", "G1", "S1");

    QrTokenPayload payload = signer.verify(ticket.token(), NOW);
    assertThat(payload.sid()).isEqualTo("S1");
    assertThat(payload.gid()).isEqualTo("G1");
    assertThat(payload.sat()).isEqualTo(START.getEpochSecond());
    assertThat(ticket.url()).isEqualTo("http://localhost:5173/r?t=" + ticket.token());
    verify(images).toPngBase64(ticket.url(), ClassSessionServiceImpl.QR_SIZE_PX);
    assertThat(ticket.pngBase64()).isEqualTo("PNG");
    assertThat(ticket.expiresAt()).isEqualTo(Instant.ofEpochSecond(payload.exp()));
    assertThat(ticket.sessionEndsAt()).isEqualTo(START.plusSeconds(300));
    assertThat(ticket.attendeeCount()).isEqualTo(7);
    assertThat(ticket.blockedAttempts()).isEqualTo(2);
  }

  @Test
  void issueQrForClosedSessionIsConflict() {
    ClassSession closed = new ClassSession("S1", "G1", "Grupo A", START, 5, 3, START, 0);
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(sessions.findById("G1", "S1")).thenReturn(Optional.of(closed));

    assertThatThrownBy(() -> service.issueQr("t1", "G1", "S1"))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void issueQrForForeignGroupIsNotFound() {
    when(groups.findById("t2", "G1")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.issueQr("t2", "G1", "S1"))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void historyChecksOwnerAndDelegates() {
    Page<ClassSession> page = new Page<>(List.of(OPEN), "next");
    when(groups.findById("t1", "G1")).thenReturn(Optional.of(GROUP));
    when(sessions.history("G1", "c")).thenReturn(page);

    assertThat(service.history("t1", "G1", "c")).isEqualTo(page);
  }

  @Test
  void historyOfForeignGroupIsNotFound() {
    when(groups.findById("t2", "G1")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.history("t2", "G1", null))
        .isInstanceOf(ResourceNotFoundException.class);
  }
}
