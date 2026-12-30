package com.urielhernandez.asistenciaqr.dto.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida con {@code InputValidators.isValidStudentName}; {@code null} se considera válido (usar
 * {@code @NotNull}).
 */
@Documented
@Constraint(validatedBy = StudentNameValidator.class)
@Target({
  ElementType.FIELD,
  ElementType.PARAMETER,
  ElementType.RECORD_COMPONENT,
  ElementType.TYPE_USE
})
@Retention(RetentionPolicy.RUNTIME)
public @interface StudentName {
  /** Mensaje de error. */
  String message() default "Debe tener de 2 a 120 caracteres";

  /** Grupos de validación. */
  Class<?>[] groups() default {};

  /** Carga útil asociada. */
  Class<? extends Payload>[] payload() default {};
}
