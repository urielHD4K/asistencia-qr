package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.dto.CsvImportResponse;
import com.urielhernandez.asistenciaqr.dto.CsvImportResponse.RejectedRowResponse;
import com.urielhernandez.asistenciaqr.dto.UploadTicketResponse;
import com.urielhernandez.asistenciaqr.service.CsvImportService;
import com.urielhernandez.asistenciaqr.service.CsvImportService.CsvImportResult;
import com.urielhernandez.asistenciaqr.service.CsvImportService.UploadTicket;
import com.urielhernandez.asistenciaqr.service.CsvImportServiceImpl;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Importación de alumnos desde CSV (requisitos 4.1 a 4.6). */
@RestController
public class CsvImportController {

  private static final String ULID_MESSAGE = "Debe ser un ULID válido";

  private final CsvImportService csvImportService;

  /**
   * Crea el controlador.
   *
   * @param csvImportService casos de uso de importación
   */
  public CsvImportController(CsvImportService csvImportService) {
    this.csvImportService = csvImportService;
  }

  /**
   * Genera una URL prefirmada para subir el CSV.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @return 201 con los datos de la carga
   */
  @PostMapping("/api/v1/groups/{gid}/imports")
  public ResponseEntity<UploadTicketResponse> requestUpload(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid) {
    UploadTicket ticket = csvImportService.requestUpload(teacherId, gid);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            new UploadTicketResponse(
                ticket.uploadId(),
                ticket.url(),
                ticket.expiresAt(),
                CsvImportServiceImpl.MAX_BYTES));
  }

  /**
   * Procesa un CSV ya subido.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param uploadId ULID de la carga
   * @return resumen de la importación
   */
  @PostMapping("/api/v1/groups/{gid}/imports/{uploadId}/process")
  public CsvImportResponse process(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE)
          String uploadId) {
    CsvImportResult result = csvImportService.process(teacherId, gid, uploadId);
    return new CsvImportResponse(
        result.enrolled(),
        result.rejected(),
        result.rejectedRows().stream()
            .map(r -> new RejectedRowResponse(r.line(), r.reason()))
            .toList());
  }
}
