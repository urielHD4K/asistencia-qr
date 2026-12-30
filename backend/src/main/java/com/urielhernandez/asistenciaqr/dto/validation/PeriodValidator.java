package com.urielhernandez.asistenciaqr.dto.validation;

import com.urielhernandez.asistenciaqr.util.InputValidators;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Validador de {@link Period}. */
public class PeriodValidator implements ConstraintValidator<Period, String> {
  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    return value == null || InputValidators.isValidPeriod(value);
  }
}
