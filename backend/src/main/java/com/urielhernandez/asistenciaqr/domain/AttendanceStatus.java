package com.urielhernandez.asistenciaqr.domain;

/**
 * Estado de un Registro_Asistencia.
 *
 * <p>El código usa nombres en inglés; la API y la UI muestran la etiqueta en español: PRESENT =
 * PRESENTE, LATE = RETARDO, ABSENT = AUSENTE, EXCUSED = JUSTIFICADO.
 */
public enum AttendanceStatus {
  PRESENT("PRESENTE"),
  LATE("RETARDO"),
  ABSENT("AUSENTE"),
  EXCUSED("JUSTIFICADO");

  private final String label;

  AttendanceStatus(String label) {
    this.label = label;
  }

  /** Etiqueta en español que se expone en la API y la UI. */
  public String label() {
    return label;
  }

  /** Convierte una etiqueta en español a su estado. */
  public static AttendanceStatus fromLabel(String label) {
    for (AttendanceStatus s : values()) {
      if (s.label.equalsIgnoreCase(label)) {
        return s;
      }
    }
    throw new IllegalArgumentException("Estado de asistencia desconocido: " + label);
  }

  /** Cuenta como asistencia para el porcentaje (PRESENTE, RETARDO o JUSTIFICADO). */
  public boolean countsAsAttended() {
    return this != ABSENT;
  }
}
