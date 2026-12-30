package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.dto.validation.Period;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Petición para actualizar un grupo. Los textos se recortan con {@code trim} antes de validar.
 *
 * @param name nombre del grupo, 3 a 80 caracteres
 * @param subject materia, 3 a 80 caracteres
 * @param period periodo {@code AAAA-N}
 */
public record UpdateGroupRequest(
    @NotBlank @Size(min = 3, max = 80) String name,
    @NotBlank @Size(min = 3, max = 80) String subject,
    @NotNull @Period String period) {

  /** Recorta los campos de texto. */
  public UpdateGroupRequest {
    name = name == null ? null : name.trim();
    subject = subject == null ? null : subject.trim();
    period = period == null ? null : period.trim();
  }
}
