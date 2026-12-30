package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fake en memoria de {@link GroupRepository}: subclase que sobrescribe todos los métodos públicos y
 * nunca toca DynamoDB (el {@code TableProvider} es {@code null}). Respeta la clave {@code
 * (teacherId, groupId)} y la unicidad de nombre por profesor y periodo.
 */
class InMemoryGroupRepository extends GroupRepository {

  final Map<String, Group> groups = new LinkedHashMap<>();

  InMemoryGroupRepository() {
    super(null);
  }

  private static String key(String teacherId, String groupId) {
    return teacherId + "|" + groupId;
  }

  private boolean nameTaken(Group candidate, String ignoreId) {
    return groups.values().stream()
        .anyMatch(
            g ->
                g.teacherId().equals(candidate.teacherId())
                    && g.period().equals(candidate.period())
                    && g.name().equalsIgnoreCase(candidate.name())
                    && !g.id().equals(ignoreId));
  }

  @Override
  public List<Group> findByTeacher(String teacherId) {
    return new ArrayList<>(
        groups.values().stream().filter(g -> g.teacherId().equals(teacherId)).toList());
  }

  @Override
  public Optional<Group> findById(String teacherId, String groupId) {
    return Optional.ofNullable(groups.get(key(teacherId, groupId)));
  }

  @Override
  public void create(Group group) {
    if (groups.containsKey(key(group.teacherId(), group.id())) || nameTaken(group, null)) {
      throw new ConflictException("duplicado");
    }
    groups.put(key(group.teacherId(), group.id()), group);
  }

  @Override
  public void update(Group previous, Group updated) {
    if (!groups.containsKey(key(updated.teacherId(), updated.id()))
        || nameTaken(updated, updated.id())) {
      throw new ConflictException("duplicado");
    }
    groups.put(key(updated.teacherId(), updated.id()), updated);
  }

  @Override
  public void delete(Group group) {
    groups.remove(key(group.teacherId(), group.id()));
  }
}
