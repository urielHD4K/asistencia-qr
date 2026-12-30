package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.dto.validation.ValidSessionParams;

/**
 * Petición para iniciar una Sesión_Clase. Campos nulos toman los valores por defecto: duración 5
 * minutos y umbral de retardo 3 minutos.
 */
@ValidSessionParams
public record StartSessionRequest(Integer durationMinutes, Integer lateThresholdMinutes) {

  public static final int DEFAULT_DURATION_MINUTES = 5;
  public static final int DEFAULT_LATE_THRESHOLD_MINUTES = 3;

  /** Duración en minutos, o el valor por defecto si no se indicó. */
  public int effectiveDurationMinutes() {
    return durationMinutes != null ? durationMinutes : DEFAULT_DURATION_MINUTES;
  }

  /** Umbral de retardo en minutos, o el valor por defecto si no se indicó. */
  public int effectiveLateThresholdMinutes() {
    return lateThresholdMinutes != null ? lateThresholdMinutes : DEFAULT_LATE_THRESHOLD_MINUTES;
  }

  /** Devuelve una copia con los valores por defecto aplicados. */
  public StartSessionRequest withDefaults() {
    return new StartSessionRequest(effectiveDurationMinutes(), effectiveLateThresholdMinutes());
  }
}
