package com.urielhernandez.asistenciaqr.service;

/**
 * Parámetros para iniciar una Sesión_Clase, ya validados. Valores nulos toman los defaults.
 *
 * @param durationMinutes duración en minutos, o {@code null} para 5
 * @param lateThresholdMinutes umbral de retardo en minutos, o {@code null} para 3
 */
public record StartSessionCommand(Integer durationMinutes, Integer lateThresholdMinutes) {

  /** Duración por defecto en minutos. */
  public static final int DEFAULT_DURATION_MINUTES = 5;

  /** Umbral de retardo por defecto en minutos. */
  public static final int DEFAULT_LATE_THRESHOLD_MINUTES = 3;

  /**
   * Duración efectiva.
   *
   * @return duración indicada o la de defecto
   */
  public int effectiveDuration() {
    return durationMinutes != null ? durationMinutes : DEFAULT_DURATION_MINUTES;
  }

  /**
   * Umbral efectivo.
   *
   * @return umbral indicado o el de defecto
   */
  public int effectiveLateThreshold() {
    return lateThresholdMinutes != null ? lateThresholdMinutes : DEFAULT_LATE_THRESHOLD_MINUTES;
  }
}
