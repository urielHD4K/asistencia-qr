package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Corrección manual del estado de asistencia (requisito 7.2).
 *
 * @param status PRESENTE, RETARDO, AUSENTE o JUSTIFICADO; también acepta los nombres del enum
 *     (PRESENT, LATE, ABSENT, EXCUSED), sin distinguir mayúsculas
 */
public record CorrectAttendanceRequest(
    @NotNull
        @Pattern(
            regexp = "(?i)PRESENTE|RETARDO|AUSENTE|JUSTIFICADO|PRESENT|LATE|ABSENT|EXCUSED",
            message = "Debe ser PRESENTE, RETARDO, AUSENTE o JUSTIFICADO")
        String status) {

  /** Estado de dominio correspondiente; solo llamar tras la validación. */
  public AttendanceStatus toStatus() {
    for (AttendanceStatus s : AttendanceStatus.values()) {
      if (s.name().equalsIgnoreCase(status)) {
        return s;
      }
    }
    return AttendanceStatus.fromLabel(status);
  }
}
