package com.urielhernandez.asistenciaqr.repository.item;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Student;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StudentEnrollmentItemTest {

  @Test
  void studentItemUsesProfileKeysAndRoundTrips() {
    Student student = new Student("A12345", "Ana Peña", "ana@example.com", false);
    StudentItem item = StudentItem.from(student);

    assertThat(item.getPk()).isEqualTo("STUDENT#A12345");
    assertThat(item.getSk()).isEqualTo("PROFILE");
    assertThat(item.toDomain()).isEqualTo(student);
  }

  @Test
  void studentItemTreatsMissingAnonymizedAsFalse() {
    StudentItem item = StudentItem.from(new Student("A12345", "Ana", null, false));
    item.setAnonymized(null);

    assertThat(item.toDomain().anonymized()).isFalse();
  }

  @Test
  void enrollmentItemUsesGroupAndGsi1KeysAndRoundTrips() {
    Enrollment enrollment =
        new Enrollment("01GID", "A12345", "Ana", null, Instant.parse("2026-01-10T15:00:00Z"));
    EnrollmentItem item = EnrollmentItem.from(enrollment);

    assertThat(item.getPk()).isEqualTo("GROUP#01GID");
    assertThat(item.getSk()).isEqualTo("STUDENT#A12345");
    assertThat(item.getGsi1pk()).isEqualTo("STUDENT#A12345");
    assertThat(item.getGsi1sk()).isEqualTo("GROUP#01GID");
    assertThat(item.toDomain()).isEqualTo(enrollment);
  }
}
