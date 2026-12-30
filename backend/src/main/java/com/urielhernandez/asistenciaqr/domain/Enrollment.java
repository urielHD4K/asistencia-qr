package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;

/**
 * Inscripción de un alumno en un grupo.
 *
 * @param groupId ULID del grupo
 * @param matricula matrícula del alumno
 * @param name nombre del alumno al inscribirse
 * @param email correo del alumno, puede ser nulo
 * @param enrolledAt instante de inscripción
 */
public record Enrollment(
    String groupId, String matricula, String name, String email, Instant enrolledAt) {}
