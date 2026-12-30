package com.urielhernandez.asistenciaqr.dto;

import java.time.Instant;

/**
 * Confirmación de un registro de asistencia.
 *
 * @param studentName nombre del alumno
 * @param matricula matrícula normalizada
 * @param status etiqueta en español (PRESENTE o RETARDO)
 * @param recordedAt instante del registro
 */
public record AttendanceRegisteredResponse(
    String studentName, String matricula, String status, Instant recordedAt) {}
