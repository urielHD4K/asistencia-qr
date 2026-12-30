package com.urielhernandez.asistenciaqr.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GroupRepositoryIntegrationTest extends DynamoDbIntegrationTest {

  private static final String TEACHER = "teacher-1";
  private static final Instant NOW = Instant.parse("2026-01-10T15:00:00Z");

  private GroupRepository repository;

  @BeforeEach
  void setUp() {
    repository = groupRepository();
  }

  @Test
  void createsAndReadsGroup() {
    Group group = group("01GID1", "Cálculo I", "2026-1");
    repository.create(group);

    assertThat(repository.findById(TEACHER, "01GID1")).contains(group);
    assertThat(repository.findByTeacher(TEACHER)).containsExactly(group);
    assertThat(repository.findById("other", "01GID1")).isEmpty();
  }

  @Test
  void rejectsDuplicateNameInSamePeriodEvenWithDifferentAccentsOrCase() {
    repository.create(group("01GID1", "Cálculo I", "2026-1"));

    assertThatThrownBy(() -> repository.create(group("01GID2", "Cálculo I", "2026-1")))
        .isInstanceOf(ConflictException.class);
    assertThatThrownBy(() -> repository.create(group("01GID3", "  CALCULO i ", "2026-1")))
        .isInstanceOf(ConflictException.class);
    assertThat(repository.findByTeacher(TEACHER)).hasSize(1);

    repository.create(group("01GID4", "Cálculo I", "2026-2"));
    assertThat(repository.findByTeacher(TEACHER)).hasSize(2);
  }

  @Test
  void updateMovesNameLockAndFreesOldName() {
    Group original = group("01GID1", "Álgebra", "2026-1");
    repository.create(original);
    Group renamed = group("01GID1", "Geometría", "2026-1");

    repository.update(original, renamed);

    assertThat(repository.findById(TEACHER, "01GID1")).contains(renamed);
    assertThatThrownBy(() -> repository.create(group("01GID2", "geometria", "2026-1")))
        .isInstanceOf(ConflictException.class);
    repository.create(group("01GID3", "Álgebra", "2026-1"));
    assertThat(repository.findByTeacher(TEACHER)).hasSize(2);
  }

  @Test
  void updateToTakenNameFailsWithoutChanges() {
    Group first = group("01GID1", "Álgebra", "2026-1");
    Group second = group("01GID2", "Física", "2026-1");
    repository.create(first);
    repository.create(second);

    assertThatThrownBy(() -> repository.update(second, group("01GID2", "ALGEBRA", "2026-1")))
        .isInstanceOf(ConflictException.class);
    assertThat(repository.findById(TEACHER, "01GID2")).contains(second);
  }

  @Test
  void deleteCascadesToEverythingExceptStudentProfiles() {
    Group group = group("01GID1", "Química", "2026-1");
    repository.create(group);
    Group other = group("01GID9", "Biología", "2026-1");
    repository.create(other);
    EnrollmentRepository enrollments = enrollmentRepository();
    for (String matricula : List.of("A0001", "A0002")) {
      enrollments.enroll(
          new Student(matricula, "Alumno " + matricula, null, false),
          new Enrollment("01GID1", matricula, "Alumno " + matricula, null, NOW));
    }
    String startedAt = "2026-01-10T15:00:00Z";
    for (String sid : List.of("01SID1", "01SID2")) {
      putRaw(Keys.group("01GID1"), Keys.sessionSort(startedAt, sid), "sid", sid);
      putRaw(Keys.session(sid), Keys.student("A0001"), "status", "PRESENTE");
      putRaw(Keys.session(sid), Keys.device("abc123"), "matricula", "A0001");
    }
    putRaw(Keys.group("01GID1"), "OPEN_SESSION", "sid", "01SID2");
    putRaw(Keys.group("01GID1"), Keys.upload("01UP1"), "s3Key", "csv/x.csv");
    putRaw(Keys.session("01SIDX"), Keys.student("A0001"), "status", "PRESENTE");

    repository.delete(group);

    List<String> remaining =
        scanAll().stream().map(i -> i.get("PK").s() + "|" + i.get("SK").s()).toList();
    assertThat(remaining)
        .containsExactlyInAnyOrder(
            Keys.student("A0001") + "|PROFILE",
            Keys.student("A0002") + "|PROFILE",
            Keys.teacher(TEACHER) + "|" + Keys.group("01GID9"),
            Keys.teacher(TEACHER) + "|" + Keys.groupName("2026-1", "Biología"),
            Keys.session("01SIDX") + "|" + Keys.student("A0001"));
    repository.create(group("01GID5", "Química", "2026-1"));
  }

  private static Group group(String id, String name, String period) {
    return new Group(id, TEACHER, name, "Ciencias", period, NOW);
  }
}
