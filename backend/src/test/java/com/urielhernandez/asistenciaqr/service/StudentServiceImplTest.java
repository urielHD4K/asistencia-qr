package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.repository.StudentRepository;
import com.urielhernandez.asistenciaqr.util.AttendanceCalculator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StudentServiceImplTest {
  private static final Instant NOW = Instant.parse("2026-01-10T15:00:00Z");
  private static final Group GROUP = new Group("G1", "T1", "Grupo A", "Mate", "2026-1", NOW);

  private GroupRepository groups;
  private StudentRepository students;
  private EnrollmentRepository enrollments;
  private StudentServiceImpl service;

  @BeforeEach
  void setUp() {
    groups = mock(GroupRepository.class);
    students = mock(StudentRepository.class);
    enrollments = mock(EnrollmentRepository.class);
    when(groups.findById(anyString(), anyString())).thenReturn(Optional.empty());
    when(groups.findById("T1", "G1")).thenReturn(Optional.of(GROUP));
    service =
        new StudentServiceImpl(groups, students, enrollments, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void addNormalizesAndEnrolls() {
    Enrollment e = service.add("T1", "G1", "abc123", "  Ana López ", " ");
    assertThat(e).isEqualTo(new Enrollment("G1", "ABC123", "Ana López", null, NOW));
    verify(enrollments).enroll(new Student("ABC123", "Ana López", null, false), e);
  }

  @Test
  void enrollmentTimeIsTruncatedSoSessionStartedInSameSecondApplies() {
    StudentServiceImpl subMillis =
        new StudentServiceImpl(
            groups, students, enrollments, Clock.fixed(NOW.plusMillis(789), ZoneOffset.UTC));

    Enrollment e = subMillis.add("T1", "G1", "ABC123", "Ana López", null);

    assertThat(e.enrolledAt()).isEqualTo(NOW);
    ClassSession session = new ClassSession("S1", "G1", "Grupo A", NOW, 5, 3, NOW, 0);
    assertThat(
            AttendanceCalculator.deriveSessionAttendance(
                List.of(e), session, List.of(), NOW.plusSeconds(600)))
        .extracting(SessionAttendanceEntry::status)
        .containsExactly(AttendanceStatus.ABSENT);
  }

  @Test
  void addAlreadyEnrolledPropagatesConflict() {
    doThrow(new ConflictException()).when(enrollments).enroll(any(), any());
    assertThatThrownBy(() -> service.add("T1", "G1", "ABC123", "Ana", "a@b.mx"))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void foreignGroupIsNotFound() {
    assertThatThrownBy(() -> service.add("T2", "G1", "ABC123", "Ana", null))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.list("T2", "G1"))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.remove("T2", "G1", "ABC123"))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(enrollments, never()).enroll(any(), any());
  }

  @Test
  void listSortsBySpanishName() {
    when(enrollments.findByGroup("G1"))
        .thenReturn(
            List.of(
                enrollment("A1111", "Óscar"),
                enrollment("A2222", "ñandú"),
                enrollment("A3333", "álvaro"),
                enrollment("A4444", "Nora")));
    assertThat(service.list("T1", "G1"))
        .extracting(Enrollment::name)
        .containsExactly("álvaro", "Nora", "ñandú", "Óscar");
  }

  @Test
  void removeDeletesOrFails() {
    when(enrollments.delete("G1", "ABC123")).thenReturn(true);
    service.remove("T1", "G1", "abc123");
    verify(enrollments).delete("G1", "ABC123");

    assertThatThrownBy(() -> service.remove("T1", "G1", "ZZZZ99"))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.remove("T1", "G1", "a!"))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void anonymizeWhenInOwnGroup() {
    when(enrollments.findByStudent("ABC123"))
        .thenReturn(
            List.of(
                new Enrollment("OTHER", "ABC123", "Ana", null, NOW), enrollment("ABC123", "Ana")));
    service.anonymize("T1", "abc123");
    verify(students).anonymize("ABC123", StudentServiceImpl.ANONYMIZED_NAME, null);
    verify(enrollments).anonymize("ABC123", StudentServiceImpl.ANONYMIZED_NAME, null);
  }

  @Test
  void anonymizeOutsideOwnGroupsIsNotFound() {
    when(enrollments.findByStudent("ABC123"))
        .thenReturn(List.of(new Enrollment("OTHER", "ABC123", "Ana", null, NOW)));
    assertThatThrownBy(() -> service.anonymize("T1", "ABC123"))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> service.anonymize("T1", "x"))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(students, never()).anonymize(anyString(), anyString(), any());
  }

  private static Enrollment enrollment(String matricula, String name) {
    return new Enrollment("G1", matricula, name, null, NOW);
  }
}
