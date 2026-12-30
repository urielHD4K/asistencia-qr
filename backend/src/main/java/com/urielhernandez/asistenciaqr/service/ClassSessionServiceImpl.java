package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.Page;
import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import com.urielhernandez.asistenciaqr.util.QrImageGenerator;
import com.urielhernandez.asistenciaqr.util.QrTokenSigner;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Implementación de {@link ClassSessionService}.
 *
 * <p>Cerrar una sesión que ya terminó por tiempo responde 409, igual que una cerrada manualmente:
 * en ambos casos la sesión ya no admite registros y la API documenta 409 para "ya cerrada".
 */
@Service
public class ClassSessionServiceImpl implements ClassSessionService {

  static final String GROUP_NOT_FOUND = "El grupo no existe";
  static final String SESSION_NOT_FOUND = "La sesión no existe";
  static final String SESSION_CLOSED = "La sesión ya está cerrada";
  static final int QR_SIZE_PX = 512;

  private final GroupRepository groups;
  private final ClassSessionRepository sessions;
  private final AttendanceRepository attendance;
  private final QrTokenSigner signer;
  private final QrImageGenerator images;
  private final IdGenerator ids;
  private final Clock clock;
  private final String frontendBaseUrl;

  /**
   * Crea el servicio.
   *
   * @param groups repositorio de grupos
   * @param sessions repositorio de sesiones
   * @param attendance repositorio de asistencia
   * @param signer firmador del Token_QR
   * @param images generador de PNG
   * @param ids generador de ULID
   * @param clock reloj
   * @param frontendBaseUrl URL base del frontend, sin barra final
   */
  public ClassSessionServiceImpl(
      GroupRepository groups,
      ClassSessionRepository sessions,
      AttendanceRepository attendance,
      QrTokenSigner signer,
      QrImageGenerator images,
      IdGenerator ids,
      Clock clock,
      @Value("${app.frontend.base-url:http://localhost:5173}") String frontendBaseUrl) {
    this.groups = groups;
    this.sessions = sessions;
    this.attendance = attendance;
    this.signer = signer;
    this.images = images;
    this.ids = ids;
    this.clock = clock;
    this.frontendBaseUrl =
        frontendBaseUrl.endsWith("/")
            ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
            : frontendBaseUrl;
  }

  @Override
  public ClassSession start(String teacherId, String groupId, StartSessionCommand command) {
    Group group = requireGroup(teacherId, groupId);
    ClassSession session =
        new ClassSession(
            ids.newId(),
            group.id(),
            group.name(),
            clock.instant().truncatedTo(ChronoUnit.SECONDS),
            command.effectiveDuration(),
            command.effectiveLateThreshold(),
            null,
            0);
    sessions.start(session);
    return session;
  }

  @Override
  public ClassSession close(String teacherId, String groupId, String sessionId) {
    ClassSession session = requireSession(teacherId, groupId, sessionId);
    Instant now = clock.instant();
    if (session.effectiveStatus(now) == SessionStatus.CLOSED) {
      throw new ConflictException(SESSION_CLOSED);
    }
    return sessions.close(session, now);
  }

  @Override
  public QrTicket issueQr(String teacherId, String groupId, String sessionId) {
    ClassSession session = requireSession(teacherId, groupId, sessionId);
    Instant now = clock.instant();
    if (session.effectiveStatus(now) == SessionStatus.CLOSED) {
      throw new ConflictException(SESSION_CLOSED);
    }
    String token = signer.issue(session.id(), session.groupId(), session.startedAt());
    String url = frontendBaseUrl + "/r?t=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    return new QrTicket(
        token,
        url,
        images.toPngBase64(url, QR_SIZE_PX),
        Instant.ofEpochSecond(now.plus(QrTokenSigner.TOKEN_TTL).getEpochSecond()),
        session.endsAt(),
        attendance.countBySession(session.id()),
        session.blockedAttempts());
  }

  @Override
  public Page<ClassSession> history(String teacherId, String groupId, String cursor) {
    requireGroup(teacherId, groupId);
    return sessions.history(groupId, cursor);
  }

  private Group requireGroup(String teacherId, String groupId) {
    return groups
        .findById(teacherId, groupId)
        .orElseThrow(() -> new ResourceNotFoundException(GROUP_NOT_FOUND));
  }

  private ClassSession requireSession(String teacherId, String groupId, String sessionId) {
    requireGroup(teacherId, groupId);
    return sessions
        .findById(groupId, sessionId)
        .orElseThrow(() -> new ResourceNotFoundException(SESSION_NOT_FOUND));
  }
}
