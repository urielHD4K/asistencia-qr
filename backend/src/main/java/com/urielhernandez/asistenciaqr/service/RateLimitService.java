package com.urielhernandez.asistenciaqr.service;

/** Límite de intentos de registro por IP y minuto (requisito 6.9). */
public interface RateLimitService {

  /**
   * Cuenta un intento de la IP y falla si supera el límite del minuto actual.
   *
   * @param clientIp IP del cliente; nula o vacía se trata como {@code unknown}
   * @throws com.urielhernandez.asistenciaqr.exception.RateLimitExceededException si se supera
   */
  void check(String clientIp);
}
