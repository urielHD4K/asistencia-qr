package com.urielhernandez.asistenciaqr.dto.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida con {@code InputValidators.isValidDeviceId}; {@code null} se considera válido (usar
 * {@code @NotNull}).
 */
@Documented
@Constraint(validatedBy = DeviceIdValidator.class)
@Target({
  ElementType.FIELD,
  ElementType.PARAMETER,
  ElementType.RECORD_COMPONENT,
  ElementType.TYPE_USE
})
@Retention(RetentionPolicy.RUNTIME)
public @interface DeviceId {
  String message() default "Debe ser un UUID v4";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
