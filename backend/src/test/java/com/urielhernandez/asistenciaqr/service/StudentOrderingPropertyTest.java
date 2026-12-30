package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.repository.StudentRepository;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/** Property 15: Orden de alumnos. **Validates: Requirements 3.4** */
class StudentOrderingPropertyTest {
  private static final Instant NOW = Instant.parse("2026-01-10T15:00:00Z");

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 15: Orden de alumnos")
  void listIsSpanishSortedPermutation(@ForAll("enrollments") List<Enrollment> input) {
    GroupRepository groups = mock(GroupRepository.class);
    EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    when(groups.findById("T1", "G1"))
        .thenReturn(Optional.of(new Group("G1", "T1", "Grupo", "Mate", "2026-1", NOW)));
    when(enrollments.findByGroup("G1")).thenReturn(input);
    StudentServiceImpl service =
        new StudentServiceImpl(
            groups, mock(StudentRepository.class), enrollments, Clock.systemUTC());

    List<Enrollment> result = service.list("T1", "G1");

    assertThat(result).containsExactlyInAnyOrderElementsOf(input);
    Collator collator = Collator.getInstance(Locale.forLanguageTag("es-MX"));
    collator.setStrength(Collator.PRIMARY);
    for (int i = 1; i < result.size(); i++) {
      assertThat(collator.compare(result.get(i - 1).name(), result.get(i).name()))
          .isLessThanOrEqualTo(0);
    }
  }

  @Provide
  Arbitrary<List<Enrollment>> enrollments() {
    Arbitrary<String> names =
        Arbitraries.strings().withChars("aAáÁeÉiíoÓuÚüñÑnNzZ ").ofMinLength(2).ofMaxLength(12);
    Arbitrary<String> ids = Arbitraries.strings().alpha().numeric().ofMinLength(4).ofMaxLength(8);
    return Combinators.combine(ids, names)
        .as((id, name) -> new Enrollment("G1", id.toUpperCase(Locale.ROOT), name, null, NOW))
        .list()
        .ofMaxSize(30)
        .map(ArrayList::new);
  }
}
