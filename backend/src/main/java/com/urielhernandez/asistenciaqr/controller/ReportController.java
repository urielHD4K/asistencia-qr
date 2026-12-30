package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.dto.CreateReportRequest;
import com.urielhernandez.asistenciaqr.dto.ReportResponse;
import com.urielhernandez.asistenciaqr.service.ReportService;
import com.urielhernandez.asistenciaqr.service.ReportService.ReportTicket;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Reportes descargables de asistencia (requisitos 9.1 a 9.4). */
@RestController
public class ReportController {

  private final ReportService reportService;

  /**
   * Crea el controlador.
   *
   * @param reportService casos de uso de reportes
   */
  public ReportController(ReportService reportService) {
    this.reportService = reportService;
  }

  /**
   * Genera un reporte y devuelve su URL de descarga.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param request formato y rango de fechas
   * @return 201 con la URL, su vencimiento y el nombre del archivo
   */
  @PostMapping("/api/v1/groups/{gid}/reports")
  public ResponseEntity<ReportResponse> create(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = "Debe ser un ULID válido")
          String gid,
      @Valid @RequestBody CreateReportRequest request) {
    ReportTicket ticket =
        reportService.generate(
            teacherId, gid, request.format(), DateRangeParams.parse(request.from(), request.to()));
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new ReportResponse(ticket.url(), ticket.expiresAt(), ticket.fileName()));
  }
}
