package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

  private static final String TEACHER = "teacher-1";
  private static final String GID = "g1";
  private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");
  private static final Instant T1 = Instant.parse("2026-02-01T15:00:00Z");
  private static final Group GROUP =
      new Group(
          GID, TEACHER, "Grupo A", "Cálculo", "2026-1", Instant.parse("2026-01-01T00:00:00Z"));
  private static final Enrollment ANA =
      new Enrollment(GID, "A001", "Ana", null, Instant.parse("2026-01-02T00:00:00Z"));
  private static final Enrollment BETO =
      new Enrollment(GID, "B002", "Beto", null, Instant.parse("2026-01-02T00:00:00Z"));
  private static final ClassSession S1 =
      new ClassSession("s1", GID, "Grupo A", T1, 10, 5, T1.plusSeconds(600), 0);

  @Mock GroupRepository groups;
  @Mock EnrollmentRepository enrollments;
  @Mock ClassSessionRepository sessions;
  @Mock AttendanceRepository attendance;

  private DashboardServiceImpl service;

  @BeforeEach
  void setUp() {
    service =
        new DashboardServiceImpl(
            groups, enrollments, sessions, attendance, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private void stubData(Instant from, Instant to) {
    when(enrollments.findByGroup(GID)).thenReturn(List.of(ANA, BETO));
    when(sessions.findClosedInRange(GID, from, to)).thenReturn(List.of(S1));
    when(attendance.findByGroupInRange(GID, from, to))
        .thenReturn(
            List.of(
                new AttendanceRecord(
                    "s1", GID, "A001", T1, AttendanceStatus.PRESENT, T1, false, null)));
  }

  @Test
  void summaryComputesPercentagesWithDerivedAbsences() {
    when(groups.findById(TEACHER, GID)).thenReturn(Optional.of(GROUP));
    Instant from = Instant.parse("2026-01-01T00:00:00Z");
    Instant to = Instant.parse("2026-12-31T00:00:00Z");
    stubData(from, to);

    AttendanceSummary summary = service.summary(TEACHER, GID, new DateRange(from, to));

    assertThat(summary.closedSessionCount()).isEqualTo(1);
    assertThat(summary.students()).extracting(s -> s.percentage()).containsExactly(100.0, 0.0);
    assertThat(summary.students().get(1).absent()).isEqualTo(1);
    assertThat(summary.groupPercentage()).isEqualTo(50.0);
  }

  @Test
  void unboundedRangeUsesSentinelBounds() {
    when(groups.findById(TEACHER, GID)).thenReturn(Optional.of(GROUP));
    stubData(DashboardServiceImpl.MIN, DashboardServiceImpl.MAX);

    assertThat(service.summary(TEACHER, GID, null).groupPercentage()).isEqualTo(50.0);
    verify(sessions).findClosedInRange(GID, DashboardServiceImpl.MIN, DashboardServiceImpl.MAX);
  }

  @Test
  void noClosedSessionsGivesNullPercentages() {
    when(groups.findById(TEACHER, GID)).thenReturn(Optional.of(GROUP));
    when(enrollments.findByGroup(GID)).thenReturn(List.of(ANA));

    AttendanceSummary summary = service.summary(TEACHER, GID, DateRange.unbounded());

    assertThat(summary.closedSessionCount()).isZero();
    assertThat(summary.groupPercentage()).isNull();
    assertThat(summary.students().get(0).percentage()).isNull();
  }

  @Test
  void foreignGroupIsNotFound() {
    when(groups.findById(TEACHER, GID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.summary(TEACHER, GID, DateRange.unbounded()))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.loadReportData(TEACHER, GID, null))
        .isInstanceOf(ResourceNotFoundException.class);
    verifyNoInteractions(enrollments, sessions, attendance);
  }

  @Test
  void loadReportDataIncludesGroupAndGenerationTime() {
    when(groups.findById(TEACHER, GID)).thenReturn(Optional.of(GROUP));
    stubData(DashboardServiceImpl.MIN, DashboardServiceImpl.MAX);

    ReportData data = service.loadReportData(TEACHER, GID, null);

    assertThat(data.groupName()).isEqualTo("Grupo A");
    assertThat(data.subject()).isEqualTo("Cálculo");
    assertThat(data.period()).isEqualTo("2026-1");
    assertThat(data.generatedAt()).isEqualTo(NOW);
    assertThat(data.range()).isEqualTo(DateRange.unbounded());
    assertThat(data.summary().groupPercentage()).isEqualTo(50.0);
  }

  @Test
  void groupPercentagesCoversEveryGroup() {
    Group empty = new Group("g2", TEACHER, "Grupo B", "Física", "2026-1", NOW);
    when(groups.findByTeacher(TEACHER)).thenReturn(List.of(GROUP, empty));
    stubData(DashboardServiceImpl.MIN, DashboardServiceImpl.MAX);

    Map<String, Double> result = service.groupPercentages(TEACHER);

    assertThat(result).containsEntry(GID, 50.0).containsEntry("g2", null).hasSize(2);
  }
}
