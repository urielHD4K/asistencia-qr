package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.dto.DashboardResponse;
import com.urielhernandez.asistenciaqr.exception.InvalidDateRangeException;
import com.urielhernandez.asistenciaqr.mapper.DashboardMapper;
import com.urielhernandez.asistenciaqr.service.DashboardService;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard de asistencia de un grupo (requisito 8).
 *
 * <p>{@code from} y {@code to} son fechas ISO {@code yyyy-MM-dd} opcionales, interpretadas en la
 * zona {@code America/Mexico_City}: {@code from} cuenta desde el inicio de su día y {@code to}
 * hasta el final de su día, ambos inclusivos.
 */
@RestController
@RequestMapping("/api/v1/groups/{gid}/dashboard")
public class DashboardController {

  /** Zona horaria con la que se interpretan las fechas del filtro. */
  static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

  private static final String DATE = "^\\d{4}-\\d{2}-\\d{2}$";
  private static final String DATE_MESSAGE = "Debe ser una fecha con formato AAAA-MM-DD";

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
      @RequestParam(required = false) @Pattern(regexp = DATE, message = DATE_MESSAGE) String from,
      @RequestParam(required = false) @Pattern(regexp = DATE, message = DATE_MESSAGE) String to) {
    return dashboardMapper.toResponse(
        dashboardService.summary(teacherId, gid, toRange(parse(from), parse(to))));
  }

  private static LocalDate parse(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      throw new InvalidDateRangeException(DATE_MESSAGE);
    }
  }

  /**
   * Convierte fechas locales en un rango de instantes.
   *
   * @param from fecha inicial o {@code null}
   * @param to fecha final o {@code null}
   * @return rango inclusivo
   */
  static DateRange toRange(LocalDate from, LocalDate to) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new InvalidDateRangeException();
    }
    Instant start = from == null ? null : from.atStartOfDay(ZONE).toInstant();
    Instant end = to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toInstant().minusMillis(1);
    return new DateRange(start, end);
  }
}
