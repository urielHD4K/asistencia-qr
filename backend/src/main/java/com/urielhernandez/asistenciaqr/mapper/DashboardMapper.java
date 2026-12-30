package com.urielhernandez.asistenciaqr.mapper;

import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import com.urielhernandez.asistenciaqr.dto.DashboardResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Convierte el resumen de asistencia en la respuesta del dashboard. */
@Mapper
public interface DashboardMapper {

  /**
   * Convierte el resumen.
   *
   * @param summary resumen calculado
   * @return respuesta
   */
  @Mapping(target = "closedSessions", expression = "java(summary.closedSessionCount())")
  DashboardResponse toResponse(AttendanceSummary summary);

  /**
   * Convierte los totales de un alumno.
   *
   * @param student totales
   * @return fila de la respuesta
   */
  @Mapping(target = "sessions", source = "applicableSessions")
  DashboardResponse.StudentStats toStats(StudentAttendance student);
}
