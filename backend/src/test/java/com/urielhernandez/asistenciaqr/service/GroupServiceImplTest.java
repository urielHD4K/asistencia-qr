package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GroupServiceImplTest {

  private static final Instant NOW = Instant.parse("2026-01-10T15:00:00Z");
  private static final Group EXISTING =
      new Group("G1", "t1", "Grupo A", "Redes", "2026-1", Instant.parse("2025-12-01T00:00:00Z"));

  @Mock private GroupRepository repository;
  @Mock private IdGenerator ids;
  private GroupServiceImpl service;

  @BeforeEach
  void setUp() {
    service = new GroupServiceImpl(repository, ids, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void createBuildsGroupWithIdClockAndTrimmedFields() {
    when(ids.newId()).thenReturn("G9");
    Group g = service.create("t1", new GroupCommand("  Grupo B ", " Redes ", "2026-1"));
    assertThat(g).isEqualTo(new Group("G9", "t1", "Grupo B", "Redes", "2026-1", NOW));
    verify(repository).create(g);
  }

  @Test
  void createPropagatesDuplicateConflict() {
    when(ids.newId()).thenReturn("G9");
    doThrow(new ConflictException("dup")).when(repository).create(any());
    assertThatThrownBy(() -> service.create("t1", new GroupCommand("Grupo A", "Redes", "2026-1")))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void listDelegatesToRepository() {
    when(repository.findByTeacher("t1")).thenReturn(List.of(EXISTING));
    assertThat(service.list("t1")).containsExactly(EXISTING);
  }

  @Test
  void getReturnsOwnGroup() {
    when(repository.findById("t1", "G1")).thenReturn(Optional.of(EXISTING));
    assertThat(service.get("t1", "G1")).isEqualTo(EXISTING);
  }

  @Test
  void getForeignOrMissingThrowsNotFound() {
    when(repository.findById("t2", "G1")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.get("t2", "G1")).isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void updateKeepsIdOwnerAndCreatedAt() {
    when(repository.findById("t1", "G1")).thenReturn(Optional.of(EXISTING));
    Group updated = service.update("t1", "G1", new GroupCommand("Grupo Z", "Bases", "2026-2"));
    assertThat(updated)
        .isEqualTo(new Group("G1", "t1", "Grupo Z", "Bases", "2026-2", EXISTING.createdAt()));
    verify(repository).update(EXISTING, updated);
  }

  @Test
  void updateMissingThrowsNotFoundWithoutWriting() {
    when(repository.findById("t1", "G1")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.update("t1", "G1", new GroupCommand("abc", "def", "2026-1")))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(repository, never()).update(any(), any());
  }

  @Test
  void deleteRemovesOwnGroup() {
    when(repository.findById("t1", "G1")).thenReturn(Optional.of(EXISTING));
    service.delete("t1", "G1");
    verify(repository).delete(EXISTING);
  }

  @Test
  void deleteMissingThrowsNotFound() {
    when(repository.findById("t1", "G1")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.delete("t1", "G1"))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(repository, never()).delete(any());
  }
}
