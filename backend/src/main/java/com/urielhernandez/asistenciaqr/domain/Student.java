package com.urielhernandez.asistenciaqr.domain;

/**
 * Perfil global de un alumno, identificado por su matrícula.
 *
 * @param matricula matrícula normalizada a mayúsculas
 * @param name nombre completo
 * @param email correo, puede ser nulo
 * @param anonymized si el alumno pidió la eliminación de sus datos
 */
public record Student(String matricula, String name, String email, boolean anonymized) {}
