package com.urielhernandez.asistenciaqr.mapper;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.dto.CreateGroupRequest;
import com.urielhernandez.asistenciaqr.dto.GroupResponse;
import com.urielhernandez.asistenciaqr.dto.UpdateGroupRequest;
import com.urielhernandez.asistenciaqr.service.GroupCommand;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Convierte entre DTO de grupo, comandos de servicio y el dominio. */
@Mapper
public interface GroupMapper {

  /**
   * Convierte la petición de alta en comando.
   *
   * @param request petición validada
   * @return comando
   */
  GroupCommand toCommand(CreateGroupRequest request);

  /**
   * Convierte la petición de actualización en comando.
   *
   * @param request petición validada
   * @return comando
   */
  GroupCommand toCommand(UpdateGroupRequest request);

  /**
   * Convierte el dominio en respuesta, sin porcentaje calculado.
   *
   * @param group grupo
   * @return respuesta
   */
  @Mapping(target = "attendancePercentage", ignore = true)
  GroupResponse toResponse(Group group);

  /**
   * Convierte el dominio en respuesta con su porcentaje de asistencia.
   *
   * @param group grupo
   * @param attendancePercentage porcentaje del grupo, o {@code null} sin sesiones cerradas
   * @return respuesta
   */
  @Mapping(target = "attendancePercentage", source = "attendancePercentage")
  GroupResponse toResponse(Group group, Double attendancePercentage);
}
