package com.urielhernandez.asistenciaqr.dto.validation;

import com.urielhernandez.asistenciaqr.dto.StartSessionRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Implementación de {@link ValidSessionParams}. */
public class SessionParamsValidator
    implements ConstraintValidator<ValidSessionParams, StartSessionRequest> {

  public static final int MIN_DURATION = 1;
  public static final int MAX_DURATION = 30;

  @Override
  public boolean isValid(StartSessionRequest value, ConstraintValidatorContext context) {
    if (value == null) {
      return true;
    }
    return isValid(value.effectiveDurationMinutes(), value.effectiveLateThresholdMinutes());
  }

  /** Regla pura: {@code 1 ≤ d ≤ 30} y {@code 0 ≤ t < d}. */
  public static boolean isValid(int durationMinutes, int lateThresholdMinutes) {
    return durationMinutes >= MIN_DURATION
        && durationMinutes <= MAX_DURATION
        && lateThresholdMinutes >= 0
        && lateThresholdMinutes < durationMinutes;
  }
}
