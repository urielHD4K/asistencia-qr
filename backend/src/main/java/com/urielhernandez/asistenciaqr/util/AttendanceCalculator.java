package com.urielhernandez.asistenciaqr.util;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Deriva ausencias y calcula porcentajes de asistencia (ADR 0006). Función pura sin E/S.
 *
 * <p>Una sesión aplica a un alumno si inició en o después de su {@code enrolledAt}; así una
 * inscripción tardía no genera ausencias retroactivas.
 */
public final class AttendanceCalculator {

  private AttendanceCalculator() {}

  /**
   * Lista de asistencia de una sesión con una fila por inscrito aplicable.
   *
   * <p>Los inscritos con registro conservan su estado. Sin registro, el estado es ABSENT si la
   * sesión está cerrada en {@code now}, o {@code null} (pendiente) si sigue abierta. Los registros
   * de otras sesiones o de matrículas no inscritas se ignoran.
   *
   * @param enrolled inscripciones del grupo
   * @param session sesión consultada
   * @param records registros de la sesión
   * @param now instante para decidir si la sesión está cerrada
   * @return filas en el orden de {@code enrolled}
   */
  public static List<SessionAttendanceEntry> deriveSessionAttendance(
      List<Enrollment> enrolled,
      ClassSession session,
      List<AttendanceRecord> records,
      Instant now) {
    Objects.requireNonNull(session, "session");
    Objects.requireNonNull(now, "now");
    boolean closed = session.effectiveStatus(now) == SessionStatus.CLOSED;
    Map<String, AttendanceRecord> byMatricula = new HashMap<>();
    for (AttendanceRecord r : records) {
      if (session.id().equals(r.sessionId())) {
        byMatricula.putIfAbsent(r.matricula(), r);
      }
    }
    List<SessionAttendanceEntry> rows = new ArrayList<>();
    for (Enrollment e : enrolled) {
      if (!applies(e, session)) {
        continue;
      }
      AttendanceRecord r = byMatricula.get(e.matricula());
      if (r != null) {
        rows.add(
            new SessionAttendanceEntry(
                e.matricula(), e.name(), r.status(), r.recordedAt(), r.manual()));
      } else {
        rows.add(
            new SessionAttendanceEntry(
                e.matricula(), e.name(), closed ? AttendanceStatus.ABSENT : null, null, false));
      }
    }
    return rows;
  }

  /**
   * Resume la asistencia de un grupo en un rango.
   *
   * @param enrolled inscripciones del grupo
   * @param closedSessions sesiones cerradas; se filtran por {@code range} sobre {@code startedAt}
   * @param records registros; se ignoran los de sesiones no incluidas
   * @param range rango inclusivo
   * @return resumen con totales, porcentajes y detalle por sesión
   */
  public static AttendanceSummary summarize(
      List<Enrollment> enrolled,
      List<ClassSession> closedSessions,
      List<AttendanceRecord> records,
      DateRange range) {
    Objects.requireNonNull(range, "range");
    List<ClassSession> sessions =
        closedSessions.stream()
            .filter(s -> range.contains(s.startedAt()))
            .sorted(Comparator.comparing(ClassSession::startedAt).thenComparing(ClassSession::id))
            .toList();
    Set<String> sessionIds = sessions.stream().map(ClassSession::id).collect(Collectors.toSet());
    Map<String, AttendanceStatus> statusByKey = new HashMap<>();
    for (AttendanceRecord r : records) {
      if (sessionIds.contains(r.sessionId())) {
        statusByKey.putIfAbsent(key(r.sessionId(), r.matricula()), r.status());
      }
    }

    List<StudentAttendance> students = new ArrayList<>();
    for (Enrollment e : enrolled) {
      Map<AttendanceStatus, Integer> totals = new EnumMap<>(AttendanceStatus.class);
      Map<String, AttendanceStatus> detail = new LinkedHashMap<>();
      for (ClassSession s : sessions) {
        if (!applies(e, s)) {
          continue;
        }
        AttendanceStatus st =
            statusByKey.getOrDefault(key(s.id(), e.matricula()), AttendanceStatus.ABSENT);
        detail.put(s.id(), st);
        totals.merge(st, 1, Integer::sum);
      }
      int applicable = detail.size();
      int attended =
          (int) detail.values().stream().filter(AttendanceStatus::countsAsAttended).count();
      Double pct =
          applicable == 0
              ? null
              : BigDecimal.valueOf(attended * 100L)
                  .divide(BigDecimal.valueOf(applicable), 1, RoundingMode.HALF_UP)
                  .doubleValue();
      students.add(
          new StudentAttendance(
              e.matricula(),
              e.name(),
              e.email(),
              totals.getOrDefault(AttendanceStatus.PRESENT, 0),
              totals.getOrDefault(AttendanceStatus.LATE, 0),
              totals.getOrDefault(AttendanceStatus.ABSENT, 0),
              totals.getOrDefault(AttendanceStatus.EXCUSED, 0),
              applicable,
              pct,
              detail));
    }
    return new AttendanceSummary(range, sessions, students, average(students));
  }

  private static Double average(List<StudentAttendance> students) {
    List<Double> pcts =
        students.stream().map(StudentAttendance::percentage).filter(Objects::nonNull).toList();
    if (pcts.isEmpty()) {
      return null;
    }
    BigDecimal sum =
        pcts.stream().map(BigDecimal::valueOf).reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(pcts.size()), 1, RoundingMode.HALF_UP).doubleValue();
  }

  private static boolean applies(Enrollment e, ClassSession s) {
    return e.enrolledAt() == null || !s.startedAt().isBefore(e.enrolledAt());
  }

  private static String key(String sessionId, String matricula) {
    return sessionId + "|" + matricula;
  }
}
