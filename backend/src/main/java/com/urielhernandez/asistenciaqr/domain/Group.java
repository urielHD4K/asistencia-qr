package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;

/**
 * Grupo de un profesor.
 *
 * @param id ULID del grupo
 * @param teacherId {@code sub} de Cognito del profesor dueño
 * @param name nombre del grupo
 * @param subject materia
 * @param period periodo {@code AAAA-N}
 * @param createdAt instante de creación
 */
public record Group(
    String id, String teacherId, String name, String subject, String period, Instant createdAt) {}
