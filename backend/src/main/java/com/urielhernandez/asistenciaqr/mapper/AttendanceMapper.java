package com.urielhernandez.asistenciaqr.mapper;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
import com.urielhernandez.asistenciaqr.dto.AttendanceRegisteredResponse;
import com.urielhernandez.asistenciaqr.dto.SessionAttendanceResponse;
import com.urielhernandez.asistenciaqr.service.RegistrationResult;
import com.urielhernandez.asistenciaqr.service.SessionAttendance;
import java.time.Instant;

/**
 * Conversiones de asistencia entre dominio y DTO. Los estados de asistencia se exponen con su
 * etiqueta en español (PRESENTE, RETARDO, AUSENTE, JUSTIFICADO).
 */
public final class AttendanceMapper {

  private AttendanceMapper() {}

  /**
   * Respuesta de un registro público.
   *
   * @param result resultado del servicio
   * @return la confirmación
   */
  public static AttendanceRegisteredResponse toRegistered(RegistrationResult result) {
    AttendanceRecord r = result.record();
    return new AttendanceRegisteredResponse(
        result.studentName(), r.matricula(), label(r.status()), r.recordedAt());
  }

  /**
   * Lista de asistencia de una sesión.
   *
   * @param attendance resultado del servicio
   * @param now instante para el estado efectivo de la sesión
   * @return la respuesta
   */
  public static SessionAttendanceResponse toResponse(SessionAttendance attendance, Instant now) {
    return new SessionAttendanceResponse(
        attendance.session().effectiveStatus(now),
        attendance.blockedAttempts(),
        attendance.entries().stream().map(AttendanceMapper::toEntry).toList());
  }

  /**
   * Fila de un registro corregido.
   *
   * @param r registro
   * @param name nombre del alumno, puede ser {@code null}
   * @return la fila
   */
  public static SessionAttendanceResponse.Entry toEntry(AttendanceRecord r, String name) {
    return new SessionAttendanceResponse.Entry(
        r.matricula(), name, label(r.status()), r.recordedAt(), r.manual());
  }

  private static SessionAttendanceResponse.Entry toEntry(SessionAttendanceEntry e) {
    return new SessionAttendanceResponse.Entry(
        e.matricula(), e.name(), label(e.status()), e.recordedAt(), e.manual());
  }

  private static String label(AttendanceStatus status) {
    return status == null ? null : status.label();
  }
}
