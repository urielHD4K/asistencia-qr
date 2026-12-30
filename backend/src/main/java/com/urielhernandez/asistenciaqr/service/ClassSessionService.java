package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Page;

/** Ciclo de vida de las sesiones de clase y emisión del QR. */
public interface ClassSessionService {

  /**
   * Inicia una sesión en un grupo propio.
   *
   * @param teacherId profesor autenticado
   * @param groupId grupo
   * @param command duración y umbral
   * @return la sesión creada
   * @throws com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException si el grupo no
   *     existe o es ajeno
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si ya hay una abierta
   */
  ClassSession start(String teacherId, String groupId, StartSessionCommand command);

  /**
   * Cierra manualmente una sesión abierta.
   *
   * @param teacherId profesor autenticado
   * @param groupId grupo
   * @param sessionId sesión
   * @return la sesión cerrada
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si ya estaba cerrada,
   *     manualmente o por tiempo
   */
  ClassSession close(String teacherId, String groupId, String sessionId);

  /**
   * Emite un Token_QR nuevo para una sesión abierta.
   *
   * @param teacherId profesor autenticado
   * @param groupId grupo
   * @param sessionId sesión
   * @return token, URL, PNG y contadores
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si la sesión está cerrada
   */
  QrTicket issueQr(String teacherId, String groupId, String sessionId);

  /**
   * Historial de sesiones del grupo, de 20 en 20.
   *
   * @param teacherId profesor autenticado
   * @param groupId grupo
   * @param cursor cursor de la página anterior o {@code null}
   * @return página de sesiones
   */
  Page<ClassSession> history(String teacherId, String groupId, String cursor);
}
