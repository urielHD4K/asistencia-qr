package com.urielhernandez.asistenciaqr.service;

import java.util.UUID;

/** Registro de asistencia desde la Página_Registro pública. */
public interface AttendanceService {

  /**
   * Registra la asistencia de un alumno con un Token_QR vigente.
   *
   * @param qrToken Token_QR escaneado
   * @param matricula matrícula capturada (se normaliza a mayúsculas)
   * @param deviceId Id_Dispositivo del navegador
   * @param clientIp IP del cliente, para el límite de intentos
   * @return el registro creado y el nombre del alumno
   */
  RegistrationResult register(String qrToken, String matricula, UUID deviceId, String clientIp);

  /**
   * Datos de la sesión que muestra la Página_Registro.
   *
   * @param qrToken Token_QR escaneado
   * @return nombre del grupo y fin de la sesión
   */
  PublicSessionInfo publicSessionInfo(String qrToken);
}
