package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.Group;
import java.util.List;

/** Casos de uso de grupos (requisito 2). Un grupo ajeno se trata como inexistente. */
public interface GroupService {

  /**
   * Crea un grupo del profesor.
   *
   * @param teacherId {@code sub} del profesor
   * @param command datos del grupo
   * @return el grupo creado
   */
  Group create(String teacherId, GroupCommand command);

  /**
   * Lista los grupos del profesor.
   *
   * @param teacherId {@code sub} del profesor
   * @return sus grupos
   */
  List<Group> list(String teacherId);

  /**
   * Obtiene un grupo propio.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @return el grupo
   */
  Group get(String teacherId, String groupId);

  /**
   * Actualiza un grupo propio.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @param command datos nuevos
   * @return el grupo actualizado
   */
  Group update(String teacherId, String groupId, GroupCommand command);

  /**
   * Elimina un grupo propio en cascada.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   */
  void delete(String teacherId, String groupId);
}
