package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.dto.HealthResponse;

/** Estado de la API sin acceso a DynamoDB ni a otros recursos. */
public interface HealthService {

  /**
   * Estado actual.
   *
   * @return estado, servicio, versión y hora UTC
   */
  HealthResponse health();
}
