package com.urielhernandez.asistenciaqr.service;

import java.util.UUID;

/**
 * Límite de intentos de registro por minuto (requisito 6.9): uno estricto por Id_Dispositivo y un
 * techo más alto por IP, porque los salones comparten IP pública por NAT (ADR 0011).
 */
public interface RateLimitService {

  /**
   * Cuenta un intento del dispositivo y de la IP, y falla si cualquiera supera su límite del minuto
   * actual. El dispositivo se evalúa primero; si ya superó su límite no se consume cupo de la IP.
   *
   * @param clientIp IP del cliente; nula o vacía se trata como {@code unknown}
   * @param deviceId Id_Dispositivo; si es nulo solo se aplica el límite por IP
   * @throws com.urielhernandez.asistenciaqr.exception.RateLimitExceededException si se supera
   */
  void check(String clientIp, UUID deviceId);
}
