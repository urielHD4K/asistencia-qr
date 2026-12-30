package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;

/**
 * Resultado de un registro de asistencia.
 *
 * @param record registro guardado
 * @param studentName nombre del alumno, para la confirmación
 */
public record RegistrationResult(AttendanceRecord record, String studentName) {}
