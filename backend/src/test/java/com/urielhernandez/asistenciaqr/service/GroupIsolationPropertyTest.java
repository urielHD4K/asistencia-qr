package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Feature: asistencia-qr, Property 14: Aislamiento entre profesores.
 *
 * <p><b>Validates: Requirements 2.2, 2.5</b>
 */
class GroupIsolationPropertyTest {

  private static final List<String> TEACHERS = List.of("t1", "t2", "t3");

  record Spec(String teacher, String name) {}

  @Provide
  Arbitrary<List<Spec>> specs() {
    Arbitrary<Spec> spec =
        Combinators.combine(
                Arbitraries.of(TEACHERS),
                Arbitraries.strings().withCharRange('a', 'z').ofMinLength(3).ofMaxLength(10))
            .as(Spec::new);
    return spec.list().ofMaxSize(15).uniqueElements(s -> s.teacher() + s.name());
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 14: Aislamiento entre profesores")
  void teachersOnlySeeAndTouchTheirOwnGroups(
      @ForAll("specs") List<Spec> specs, @ForAll("teachers") String probe) {
    InMemoryGroupRepository repo = new InMemoryGroupRepository();
    Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    GroupService service = new GroupServiceImpl(repo, new IdGenerator(clock), clock);
    Map<String, List<Group>> byTeacher = new HashMap<>();
    for (Spec s : specs) {
      Group g = service.create(s.teacher(), new GroupCommand(s.name(), "Materia", "2026-1"));
      byTeacher.computeIfAbsent(s.teacher(), k -> new java.util.ArrayList<>()).add(g);
    }

    assertThat(service.list(probe))
        .containsExactlyInAnyOrderElementsOf(byTeacher.getOrDefault(probe, List.of()));

    Map<String, Group> snapshot = Map.copyOf(repo.groups);
    for (Map.Entry<String, List<Group>> e : byTeacher.entrySet()) {
      if (e.getKey().equals(probe)) {
        continue;
      }
      for (Group foreign : e.getValue()) {
        String gid = foreign.id();
        assertThatThrownBy(() -> service.get(probe, gid))
            .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(
                () -> service.update(probe, gid, new GroupCommand("Otro", "Otra", "2026-2")))
            .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(probe, gid))
            .isInstanceOf(ResourceNotFoundException.class);
      }
    }
    assertThat(repo.groups).isEqualTo(snapshot);
  }

  @Provide
  Arbitrary<String> teachers() {
    return Arbitraries.of(TEACHERS);
  }
}
