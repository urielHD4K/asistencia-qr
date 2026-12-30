package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** Alta, baja y anonimizaciÃ³n con {@link StudentServiceImpl} real sobre DynamoDB Local. */
class StudentServiceIntegrationTest extends DynamoDbIntegrationTest {
  private static final Instant NOW = Instant.parse("2026-01-10T15:00:00Z");
  private static final String T1 = "teacher-1";
  private static final String T2 = "teacher-2";
  private static final String MAT = "A0001";
  private static final String NAME = "Zoila Quintanilla";
  private static final String EMAIL = "zoila@example.com";

  private StudentServiceImpl service;

  @BeforeEach
  void setUp() {
    GroupRepository groups = groupRepository();
    groups.create(new Group("G1", T1, "CÃ¡lculo", "Mate", "2026-1", NOW));
    groups.create(new Group("G2", T1, "Ãlgebra", "Mate", "2026-1", NOW));
    groups.create(new Group("G3", T2, "FÃ­sica", "Ciencias", "2026-1", NOW));
    service =
        new StudentServiceImpl(
            groups, studentRepository(), enrollmentRepository(), Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void addReusesExistingProfile() {
    service.add(T1, "G1", MAT, NAME, EMAIL);
    service.add(T1, "G2", MAT, "Otro Nombre", null);

    assertThat(studentRepository().findById(MAT)).contains(new Student(MAT, NAME, EMAIL, false));
    long profiles =
        scanAll().stream()
            .filter(i -> attr(i, "PK").equals("STUDENT#" + MAT))
            .filter(i -> attr(i, "SK").equals("PROFILE"))
            .count();
    assertThat(profiles).isEqualTo(1);
  }

  @Test
  void duplicateEnrollmentIsConflict() {
    service.add(T1, "G1", MAT, NAME, EMAIL);
    assertThatThrownBy(() -> service.add(T1, "G1", MAT, NAME, EMAIL))
        .isInstanceOf(ConflictException.class);
    assertThat(service.list(T1, "G1")).hasSize(1);
  }

  @Test
  void studentCanBeInGroupsOfDifferentTeachers() {
    service.add(T1, "G1", MAT, NAME, EMAIL);
    service.add(T2, "G3", MAT, NAME, EMAIL);

    assertThat(service.list(T1, "G1")).extracting(Enrollment::matricula).containsExactly(MAT);
    assertThat(service.list(T2, "G3")).extracting(Enrollment::matricula).containsExactly(MAT);
    assertThat(enrollmentRepository().findByStudent(MAT))
        .extracting(Enrollment::groupId)
        .containsExactlyInAnyOrder("G1", "G3");
  }

  @Test
  void removeDeletesEnrollmentAndKeepsAttendance() {
    service.add(T1, "G1", MAT, NAME, EMAIL);
    putRaw("SESSION#S1", "STUDENT#" + MAT, "status", "PRESENT", "matricula", MAT);

    service.remove(T1, "G1", MAT);

    assertThat(service.list(T1, "G1")).isEmpty();
    assertThat(scanAll())
        .anyMatch(
            i -> attr(i, "PK").equals("SESSION#S1") && attr(i, "SK").equals("STUDENT#" + MAT));
    assertThatThrownBy(() -> service.remove(T1, "G1", MAT))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void anonymizeReachesProfileAndAllEnrollmentsAndLeavesNoPersonalData() {
    service.add(T1, "G1", MAT, NAME, EMAIL);
    service.add(T1, "G2", MAT, NAME, EMAIL);
    service.add(T2, "G3", MAT, NAME, EMAIL);
    putRaw("SESSION#S1", "STUDENT#" + MAT, "status", "PRESENT");

    service.anonymize(T1, MAT);

    assertThat(studentRepository().findById(MAT))
        .hasValueSatisfying(
            st -> {
              assertThat(st.name()).isEqualTo(StudentServiceImpl.ANONYMIZED_NAME);
              assertThat(st.email()).isNull();
              assertThat(st.anonymized()).isTrue();
            });
    assertThat(enrollmentRepository().findByStudent(MAT))
        .hasSize(3)
        .allSatisfy(
            e -> {
              assertThat(e.name()).isEqualTo(StudentServiceImpl.ANONYMIZED_NAME);
              assertThat(e.email()).isNull();
            });
    assertThat(scanAll())
        .allSatisfy(
            item ->
                item.values()
                    .forEach(
                        v -> {
                          String text = String.valueOf(v.s());
                          assertThat(text).doesNotContain(NAME).doesNotContainIgnoringCase(EMAIL);
                        }));
    assertThat(scanAll()).anyMatch(i -> attr(i, "PK").equals("SESSION#S1"));
  }

  @Test
  void anonymizeForeignStudentIs404() {
    service.add(T2, "G3", MAT, NAME, EMAIL);

    assertThatThrownBy(() -> service.anonymize(T1, MAT))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThat(studentRepository().findById(MAT)).contains(new Student(MAT, NAME, EMAIL, false));
  }

  private static String attr(Map<String, AttributeValue> item, String key) {
    AttributeValue v = item.get(key);
    return v == null || v.s() == null ? "" : v.s();
  }
}
