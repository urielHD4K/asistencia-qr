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
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttendanceCalculatorTest {

  private static final Instant T0 = Instant.parse("2026-02-01T15:00:00Z");
  private static final Enrollment EARLY =
      new Enrollment("G", "A0001", "Ana", null, T0.minusSeconds(3600));
  private static final Enrollment LATE_ENROLL =
      new Enrollment("G", "B0002", "Beto", null, T0.plusSeconds(86400));

  private static ClassSession closed(String id, Instant start) {
    return new ClassSession(id, "G", "Grupo", start, 10, 3, start.plusSeconds(60), 0);
  }

  @Test
  void noSessionsGivesNullPercentages() {
    AttendanceSummary s =
        AttendanceCalculator.summarize(List.of(EARLY), List.of(), List.of(), DateRange.unbounded());
    assertThat(s.closedSessionCount()).isZero();
    assertThat(s.groupPercentage()).isNull();
    assertThat(s.students().get(0).percentage()).isNull();
    assertThat(s.students().get(0).applicableSessions()).isZero();
  }

  @Test
  void lateEnrollmentSkipsEarlierSessions() {
    ClassSession s1 = closed("S1", T0);
    ClassSession s2 = closed("S2", T0.plusSeconds(2 * 86400));
    AttendanceRecord r =
        new AttendanceRecord(
            "S2", "G", "B0002", s2.startedAt(), AttendanceStatus.LATE, s2.startedAt(), false, null);
    AttendanceSummary s =
        AttendanceCalculator.summarize(
            List.of(EARLY, LATE_ENROLL), List.of(s1, s2), List.of(r), DateRange.unbounded());

    StudentAttendance ana = s.students().get(0);
    StudentAttendance beto = s.students().get(1);
    assertThat(ana.absent()).isEqualTo(2);
    assertThat(ana.percentage()).isEqualTo(0.0);
    assertThat(beto.applicableSessions()).isEqualTo(1);
    assertThat(beto.late()).isEqualTo(1);
    assertThat(beto.percentage()).isEqualTo(100.0);
    assertThat(beto.statusBySession()).containsOnlyKeys("S2");
    assertThat(s.groupPercentage()).isEqualTo(50.0);

    assertThat(
            AttendanceCalculator.deriveSessionAttendance(
                List.of(EARLY, LATE_ENROLL), s1, List.of(), T0.plusSeconds(86400)))
        .extracting(SessionAttendanceEntry::matricula)
        .containsExactly("A0001");
  }

  @Test
  void openSessionWithoutRecordIsPending() {
    ClassSession open = new ClassSession("S1", "G", "Grupo", T0, 10, 3, null, 0);
    List<SessionAttendanceEntry> rows =
        AttendanceCalculator.deriveSessionAttendance(
            List.of(EARLY), open, List.of(), T0.plusSeconds(60));
    assertThat(rows.get(0).pending()).isTrue();
  }

  @Test
  void roundsHalfUp() {
    ClassSession s1 = closed("S1", T0);
    ClassSession s2 = closed("S2", T0.plusSeconds(10));
    ClassSession s3 = closed("S3", T0.plusSeconds(20));
    AttendanceRecord r =
        new AttendanceRecord("S1", "G", "A0001", T0, AttendanceStatus.EXCUSED, T0, true, T0);
    AttendanceSummary s =
        AttendanceCalculator.summarize(
            List.of(EARLY), List.of(s1, s2, s3), List.of(r), DateRange.unbounded());
    assertThat(s.students().get(0).percentage()).isEqualTo(33.3);
  }
}
