package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;

/**
 * Registro de asistencia de un alumno en una sesión de clase.
 *
 * @param sessionId ULID de la sesión
 * @param groupId ULID del grupo
 * @param matricula matrícula del alumno
 * @param sessionStartedAt instante de inicio de la sesión
 * @param status estado de asistencia
 * @param recordedAt instante del registro
 * @param manual si el estado proviene de una corrección manual
 * @param updatedAt instante de la última modificación, puede ser nulo
 */
public record AttendanceRecord(
    String sessionId,
    String groupId,
    String matricula,
    Instant sessionStartedAt,
    AttendanceStatus status,
    Instant recordedAt,
    boolean manual,
    Instant updatedAt) {}
