package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.dto.CreateGroupRequest;
import com.urielhernandez.asistenciaqr.dto.GroupResponse;
import com.urielhernandez.asistenciaqr.dto.UpdateGroupRequest;
import com.urielhernandez.asistenciaqr.mapper.GroupMapper;
import com.urielhernandez.asistenciaqr.service.DashboardService;
import com.urielhernandez.asistenciaqr.service.GroupService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Grupos del profesor autenticado (requisito 2). Un grupo ajeno responde 404. */
@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {

  /** Formato ULID de los identificadores de grupo. */
  static final String ULID = "^[0-7][0-9A-HJKMNP-TV-Z]{25}$";

  private static final String ULID_MESSAGE = "Debe ser un ULID vÃ¡lido";

  private final GroupService groupService;
  private final GroupMapper groupMapper;
  private final DashboardService dashboardService;

  /**
   * Crea el controlador.
   *
   * @param groupService casos de uso de grupos
   * @param dashboardService porcentajes de asistencia por grupo
   * @param groupMapper conversiÃ³n DTO/dominio
   */
  public GroupController(
      GroupService groupService, GroupMapper groupMapper, DashboardService dashboardService) {
    this.dashboardService = dashboardService;
    this.groupService = groupService;
    this.groupMapper = groupMapper;
  }

  /**
   * Lista los grupos del profesor con su porcentaje de asistencia (requisito 8.8).
   *
   * <p>El porcentaje cuesta tres consultas por grupo; aceptable para el volumen de la demo.
   *
   * @param teacherId profesor autenticado
   * @return sus grupos
   */
  @GetMapping
  public List<GroupResponse> list(@CurrentTeacher String teacherId) {
    Map<String, Double> percentages = dashboardService.groupPercentages(teacherId);
    return groupService.list(teacherId).stream()
        .map(g -> groupMapper.toResponse(g, percentages.get(g.id())))
        .toList();
  }

  /**
   * Crea un grupo.
   *
   * @param teacherId profesor autenticado
   * @param request datos del grupo
   * @return 201 con {@code Location}
   */
  @PostMapping
  public ResponseEntity<GroupResponse> create(
      @CurrentTeacher String teacherId, @Valid @RequestBody CreateGroupRequest request) {
    Group group = groupService.create(teacherId, groupMapper.toCommand(request));
    return ResponseEntity.created(URI.create("/api/v1/groups/" + group.id()))
        .body(groupMapper.toResponse(group));
  }

  /**
   * Obtiene un grupo propio.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @return el grupo
   */
  @GetMapping("/{gid}")
  public GroupResponse get(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = ULID, message = ULID_MESSAGE) String gid) {
    return groupMapper.toResponse(groupService.get(teacherId, gid));
  }

  /**
   * Actualiza un grupo propio.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param request datos nuevos
   * @return el grupo actualizado
   */
  @PutMapping("/{gid}")
  public GroupResponse update(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = ULID, message = ULID_MESSAGE) String gid,
      @Valid @RequestBody UpdateGroupRequest request) {
    return groupMapper.toResponse(
        groupService.update(teacherId, gid, groupMapper.toCommand(request)));
  }

  /**
   * Elimina un grupo propio en cascada.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @return 204
   */
  @DeleteMapping("/{gid}")
  public ResponseEntity<Void> delete(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = ULID, message = ULID_MESSAGE) String gid) {
    groupService.delete(teacherId, gid);
    return ResponseEntity.noContent().build();
  }
}
