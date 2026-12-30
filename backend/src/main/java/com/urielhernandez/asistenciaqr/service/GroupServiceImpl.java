package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

/** Implementación de {@link GroupService} sobre {@link GroupRepository}. */
@Service
public class GroupServiceImpl implements GroupService {

  static final String NOT_FOUND = "El grupo no existe";

  private final GroupRepository repository;
  private final IdGenerator ids;
  private final Clock clock;

  /**
   * Crea el servicio.
   *
   * @param repository repositorio de grupos
   * @param ids generador de ULID
   * @param clock reloj
   */
  public GroupServiceImpl(GroupRepository repository, IdGenerator ids, Clock clock) {
    this.repository = repository;
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public Group create(String teacherId, GroupCommand command) {
    Group group =
        new Group(
            ids.newId(),
            teacherId,
            command.name().trim(),
            command.subject().trim(),
            command.period().trim(),
            clock.instant());
    repository.create(group);
    return group;
  }

  @Override
  public List<Group> list(String teacherId) {
    return repository.findByTeacher(teacherId);
  }

  @Override
  public Group get(String teacherId, String groupId) {
    return repository
        .findById(teacherId, groupId)
        .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND));
  }

  @Override
  public Group update(String teacherId, String groupId, GroupCommand command) {
    Group previous = get(teacherId, groupId);
    Group updated =
        new Group(
            previous.id(),
            previous.teacherId(),
            command.name().trim(),
            command.subject().trim(),
            command.period().trim(),
            previous.createdAt());
    repository.update(previous, updated);
    return updated;
  }

  @Override
  public void delete(String teacherId, String groupId) {
    repository.delete(get(teacherId, groupId));
  }
}
