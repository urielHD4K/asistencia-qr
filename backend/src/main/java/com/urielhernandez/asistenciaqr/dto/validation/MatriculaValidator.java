package com.urielhernandez.asistenciaqr.dto.validation;

import com.urielhernandez.asistenciaqr.util.InputValidators;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Validador de {@link Matricula}. */
public class MatriculaValidator implements ConstraintValidator<Matricula, String> {
  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    return value == null || InputValidators.isValidMatricula(value);
  }
}
