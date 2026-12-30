package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.dto.AttendanceRegisteredResponse;
import com.urielhernandez.asistenciaqr.dto.RegisterAttendanceRequest;
import com.urielhernandez.asistenciaqr.mapper.AttendanceMapper;
import com.urielhernandez.asistenciaqr.service.AttendanceService;
import com.urielhernandez.asistenciaqr.service.PublicSessionInfo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints públicos de la Página_Registro, sin autenticación (requisito 6). */
@RestController
@RequestMapping("/api/v1/public")
public class PublicAttendanceController {

  private final AttendanceService attendanceService;

  /**
   * Crea el controlador.
   *
   * @param attendanceService casos de uso de asistencia
   */
  public PublicAttendanceController(AttendanceService attendanceService) {
    this.attendanceService = attendanceService;
  }

  /**
   * Datos de la sesión para la página; 410 si el token venció.
   *
   * @param token Token_QR
   * @return nombre del grupo y fin de la sesión
   */
  @GetMapping("/sessions")
  public PublicSessionInfo session(@RequestParam @NotBlank @Size(max = 512) String token) {
    return attendanceService.publicSessionInfo(token);
  }

  /**
   * Registra la asistencia.
   *
   * @param request token, matrícula e Id_Dispositivo
   * @param clientIp IP del cliente, para el límite de intentos
   * @return 201 con la confirmación
   */
  @PostMapping("/attendance")
  @ResponseStatus(HttpStatus.CREATED)
  public AttendanceRegisteredResponse register(
      @Valid @RequestBody RegisterAttendanceRequest request, @ClientIp String clientIp) {
    return AttendanceMapper.toRegistered(
        attendanceService.register(
            request.token(),
            request.matricula(),
            UUID.fromString(request.deviceId()),
            clientIp));
  }
}
