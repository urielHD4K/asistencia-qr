package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

class AttendanceCalculatorPropertyTest {

  private static final Instant BASE = Instant.parse("2026-02-01T15:00:00Z");
  private static final String GID = "G1";

  /** Código 0 = sin registro; 1..4 = estado. */
  private static AttendanceStatus decode(int code) {
    return code == 0 ? null : AttendanceStatus.values()[code - 1];
  }

  private static int code(List<Integer> codes, int i) {
    return codes.isEmpty() ? 0 : codes.get(i % codes.size());
  }

  private static List<Enrollment> students(int n) {
    List<Enrollment> list = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      list.add(
          new Enrollment(GID, "A" + (1000 + i), "Alumno " + i, null, BASE.minusSeconds(86400)));
    }
    return list;
  }

  private static ClassSession session(String id, Instant start) {
    return new ClassSession(id, GID, "Grupo", start, 10, 3, start.plusSeconds(600), 0);
  }

  private static AttendanceRecord record(ClassSession s, String matricula, AttendanceStatus st) {
    return new AttendanceRecord(
        s.id(), GID, matricula, s.startedAt(), st, s.startedAt().plusSeconds(30), false, null);
  }

  /** Propiedad 11. **Validates: Requirements 5.9, 7.1** */
  @Property(tries = 200)
  @Label("Feature: asistencia-qr, Property 11: Derivación de ausencias")
  void derivesAbsences(
      @ForAll @IntRange(min = 0, max = 15) int n,
      @ForAll @Size(max = 30) List<@IntRange(min = 0, max = 4) Integer> codes) {
    List<Enrollment> enrolled = students(n);
    ClassSession s = session("S1", BASE);
    List<AttendanceRecord> records = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      AttendanceStatus st = decode(code(codes, i));
      if (st != null) {
        records.add(record(s, enrolled.get(i).matricula(), st));
      }
    }
    List<SessionAttendanceEntry> rows =
        AttendanceCalculator.deriveSessionAttendance(
            enrolled, s, records, BASE.plus(Duration.ofHours(1)));

    assertThat(rows).hasSize(n);
    for (int i = 0; i < n; i++) {
      AttendanceStatus expected = decode(code(codes, i));
      assertThat(rows.get(i).matricula()).isEqualTo(enrolled.get(i).matricula());
      assertThat(rows.get(i).status())
          .isEqualTo(expected == null ? AttendanceStatus.ABSENT : expected);
    }
  }

  /** Propiedad 12. **Validates: Requirements 8.1, 8.2** */
  @Property(tries = 200)
  @Label("Feature: asistencia-qr, Property 12: Cálculo de porcentajes")
  void computesPercentages(
      @ForAll @IntRange(min = 1, max = 10) int n,
      @ForAll @IntRange(min = 1, max = 8) int m,
      @ForAll @Size(max = 80) List<@IntRange(min = 0, max = 4) Integer> codes) {
    List<Enrollment> enrolled = students(n);
    List<ClassSession> sessions = new ArrayList<>();
    List<AttendanceRecord> records = new ArrayList<>();
    for (int j = 0; j < m; j++) {
      ClassSession s = session("S" + j, BASE.plus(Duration.ofDays(j)));
      sessions.add(s);
      for (int i = 0; i < n; i++) {
        AttendanceStatus st = decode(code(codes, i * m + j));
        if (st != null) {
          records.add(record(s, enrolled.get(i).matricula(), st));
        }
      }
    }
    AttendanceSummary summary =
        AttendanceCalculator.summarize(enrolled, sessions, records, DateRange.unbounded());

    assertThat(summary.closedSessionCount()).isEqualTo(m);
    BigDecimal sum = BigDecimal.ZERO;
    for (StudentAttendance st : summary.students()) {
      assertThat(st.present() + st.late() + st.absent() + st.excused()).isEqualTo(m);
      int attended = st.present() + st.late() + st.excused();
      double expected =
          BigDecimal.valueOf(attended * 100L)
              .divide(BigDecimal.valueOf(m), 1, RoundingMode.HALF_UP)
              .doubleValue();
      assertThat(st.percentage()).isEqualTo(expected).isBetween(0.0, 100.0);
      sum = sum.add(BigDecimal.valueOf(st.percentage()));
    }
    double groupExpected = sum.divide(BigDecimal.valueOf(n), 1, RoundingMode.HALF_UP).doubleValue();
    assertThat(summary.groupPercentage()).isEqualTo(groupExpected);
  }

  /** Propiedad 13. **Validates: Requirements 8.3** */
  @Property(tries = 200)
  @Label("Feature: asistencia-qr, Property 13: Invariancia del filtro por fechas")
  void outOfRangeSessionsDoNotChangeSummary(
      @ForAll @IntRange(min = 0, max = 8) int n,
      @ForAll @IntRange(min = 0, max = 6) int inside,
      @ForAll @IntRange(min = 1, max = 6) int outside,
      @ForAll @Size(max = 60) List<@IntRange(min = 0, max = 4) Integer> codes) {
    List<Enrollment> enrolled = students(n);
    DateRange range = new DateRange(BASE, BASE.plus(Duration.ofDays(10)));
    List<ClassSession> base = new ArrayList<>();
    for (int j = 0; j < inside; j++) {
      base.add(session("IN" + j, BASE.plus(Duration.ofDays(j))));
    }
    List<ClassSession> extra = new ArrayList<>();
    for (int j = 0; j < outside; j++) {
      Instant start =
          j % 2 == 0
              ? BASE.minus(Duration.ofDays(j + 1L))
              : BASE.plus(Duration.ofDays(10)).plusSeconds(j);
      extra.add(session("OUT" + j, start));
    }
    List<AttendanceRecord> baseRecords = records(enrolled, base, codes, 0);
    List<AttendanceRecord> extraRecords = records(enrolled, extra, codes, 7);

    AttendanceSummary before = AttendanceCalculator.summarize(enrolled, base, baseRecords, range);
    List<ClassSession> allSessions = new ArrayList<>(extra);
    allSessions.addAll(base);
    List<AttendanceRecord> allRecords = new ArrayList<>(extraRecords);
    allRecords.addAll(baseRecords);
    AttendanceSummary after =
        AttendanceCalculator.summarize(enrolled, allSessions, allRecords, range);

    assertThat(after).isEqualTo(before);
  }

  private static List<AttendanceRecord> records(
      List<Enrollment> enrolled, List<ClassSession> sessions, List<Integer> codes, int offset) {
    List<AttendanceRecord> out = new ArrayList<>();
    int k = offset;
    for (ClassSession s : sessions) {
      for (Enrollment e : enrolled) {
        AttendanceStatus st = decode(code(codes, k++));
        if (st != null) {
          out.add(record(s, e.matricula(), st));
        }
      }
    }
    return out;
  }
}
