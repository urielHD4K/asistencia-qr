package com.urielhernandez.asistenciaqr.dto;

import java.time.Instant;

/**
 * Grupo devuelto por la API.
 *
 * @param id ULID del grupo
 * @param name nombre
 * @param subject materia
 * @param period periodo {@code AAAA-N}
 * @param createdAt instante de creación
 * @param attendancePercentage porcentaje de asistencia del grupo, o {@code null} si no se calculó
 */
public record GroupResponse(
    String id,
    String name,
    String subject,
    String period,
    Instant createdAt,
    Double attendancePercentage) {}
