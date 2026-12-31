package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.dto.HealthResponse;
import com.urielhernandez.asistenciaqr.service.HealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Estado público de la API, sin autenticación. */
@RestController
@RequestMapping("/api/v1/public")
public class HealthController {

  private final HealthService healthService;

  /**
   * Crea el controlador.
   *
   * @param healthService estado de la API
   */
  public HealthController(HealthService healthService) {
    this.healthService = healthService;
  }

  /**
   * Estado de la API.
   *
   * @return estado, servicio, versión y hora UTC
   */
  @GetMapping("/health")
  public HealthResponse health() {
    return healthService.health();
  }
}
