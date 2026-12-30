package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import java.util.List;

/** Gestión de alumnos de los grupos de un profesor (requisitos 3 y 11.2). */
public interface StudentService {
  /**
   * Inscribe un alumno, reutilizando su perfil si ya existe.
   *
   * @param teacherId sub del profesor
   * @param groupId id del grupo
   * @param matricula matrícula sin normalizar
   * @param name nombre
   * @param email correo, puede ser nulo
   * @return la inscripción creada
   */
  Enrollment add(String teacherId, String groupId, String matricula, String name, String email);

  /**
   * Alumnos del grupo ordenados por nombre (español, sin distinguir acentos ni mayúsculas).
   *
   * @param teacherId sub del profesor
   * @param groupId id del grupo
   * @return inscripciones ordenadas
   */
  List<Enrollment> list(String teacherId, String groupId);

  /**
   * Da de baja al alumno del grupo; sus registros de asistencia se conservan.
   *
   * @param teacherId sub del profesor
   * @param groupId id del grupo
   * @param matricula matrícula sin normalizar
   */
  void remove(String teacherId, String groupId, String matricula);

  /**
   * Anonimiza de forma definitiva el perfil y las inscripciones del alumno.
   *
   * @param teacherId sub del profesor; el alumno debe estar en al menos uno de sus grupos
   * @param matricula matrícula sin normalizar
   */
  void anonymize(String teacherId, String matricula);
}
