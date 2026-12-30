package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.dto.DashboardResponse;
import com.urielhernandez.asistenciaqr.mapper.DashboardMapper;
import com.urielhernandez.asistenciaqr.service.DashboardService;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard de asistencia de un grupo (requisito 8).
 *
 * <p>{@code from} y {@code to} son fechas ISO {@code yyyy-MM-dd} opcionales con la semántica de
 * {@link DateRangeParams}.
 */
@RestController
@RequestMapping("/api/v1/groups/{gid}/dashboard")
public class DashboardController {

  private final DashboardService dashboardService;
  private final DashboardMapper dashboardMapper;

  /**
   * Crea el controlador.
   *
   * @param dashboardService casos de uso del dashboard
   * @param dashboardMapper conversión dominio/DTO
   */
  public DashboardController(DashboardService dashboardService, DashboardMapper dashboardMapper) {
    this.dashboardService = dashboardService;
    this.dashboardMapper = dashboardMapper;
  }

  /**
   * Porcentajes del grupo en el rango.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param from fecha inicial inclusiva, opcional
   * @param to fecha final inclusiva, opcional
   * @return totales y porcentajes
   */
  @GetMapping
  public DashboardResponse dashboard(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = "Debe ser un ULID válido")
          String gid,
      @RequestParam(required = false)
          @Pattern(regexp = DateRangeParams.DATE, message = DateRangeParams.DATE_MESSAGE)
          String from,
      @RequestParam(required = false)
          @Pattern(regexp = DateRangeParams.DATE, message = DateRangeParams.DATE_MESSAGE)
          String to) {
    return dashboardMapper.toResponse(
        dashboardService.summary(teacherId, gid, DateRangeParams.parse(from, to)));
  }
}
