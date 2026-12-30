package com.urielhernandez.asistenciaqr.dto.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Valida 1 ≤ duración ≤ 30 y 0 ≤ umbral de retardo < duración (aplicando valores por defecto). */
@Documented
@Constraint(validatedBy = SessionParamsValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSessionParams {
  /** Mensaje de error. */
  String message() default
      "La duración debe estar entre 1 y 30 minutos y el retardo entre 0 y duración − 1";

  /** Grupos de validación. */
  Class<?>[] groups() default {};

  /** Carga útil asociada. */
  Class<? extends Payload>[] payload() default {};
}
