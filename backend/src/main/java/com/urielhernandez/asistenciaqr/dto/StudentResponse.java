package com.urielhernandez.asistenciaqr.dto;

import java.time.Instant;

/**
 * Alumno inscrito en un grupo.
 *
 * @param matricula matrícula normalizada
 * @param name nombre completo
 * @param email correo, puede ser nulo
 * @param enrolledAt instante de inscripción
 */
public record StudentResponse(String matricula, String name, String email, Instant enrolledAt) {}
