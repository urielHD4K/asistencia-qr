package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.SessionAttendanceEntry;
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

  /**
   * Lista de asistencia de una sesión del profesor, con ausencias derivadas.
   *
   * @param teacherId profesor autenticado
   * @param groupId id del grupo
   * @param sessionId id de la sesión
   * @return filas por inscrito e intentos bloqueados
   */
  SessionAttendance listBySession(String teacherId, String groupId, String sessionId);

  /**
   * Corrección manual del estado de un alumno en una sesión.
   *
   * @param teacherId profesor autenticado
   * @param groupId id del grupo
   * @param sessionId id de la sesión
   * @param matricula matrícula del alumno (se normaliza a mayúsculas)
   * @param status estado nuevo
   * @return la fila guardada con {@code manual=true} y el nombre del alumno inscrito
   */
  SessionAttendanceEntry correct(
      String teacherId,
      String groupId,
      String sessionId,
      String matricula,
      AttendanceStatus status);
}
