package com.urielhernandez.asistenciaqr.dto.validation;

import com.urielhernandez.asistenciaqr.util.InputValidators;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Validador de {@link DeviceId}. */
public class DeviceIdValidator implements ConstraintValidator<DeviceId, String> {
  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    return value == null || InputValidators.isValidDeviceId(value);
  }
}
