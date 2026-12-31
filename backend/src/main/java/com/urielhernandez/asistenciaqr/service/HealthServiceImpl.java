package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.dto.HealthResponse;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Implementación de {@link HealthService}. */
@Service
public class HealthServiceImpl implements HealthService {

  private final Clock clock;
  private final String version;

  /**
   * Crea el servicio.
   *
   * @param clock reloj inyectable
   * @param version versión del proyecto, filtrada por Maven en application.yml
   */
  public HealthServiceImpl(Clock clock, @Value("${app.version:unknown}") String version) {
    this.clock = clock;
    this.version = version;
  }

  @Override
  public HealthResponse health() {
    return new HealthResponse("ok", "asistenciaqr", version, clock.instant());
  }
}
