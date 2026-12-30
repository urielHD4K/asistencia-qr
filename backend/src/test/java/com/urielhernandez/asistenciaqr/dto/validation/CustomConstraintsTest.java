package com.urielhernandez.asistenciaqr.dto.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.util.InputValidators;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CustomConstraintsTest {

  record Sample(@Matricula String matricula, @Period String period, @DeviceId String deviceId) {}

  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void setUp() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void tearDown() {
    factory.close();
  }

  private Set<String> invalidFields(Sample s) {
    return validator.validate(s).stream()
        .map(ConstraintViolation::getPropertyPath)
        .map(Object::toString)
        .collect(Collectors.toSet());
  }

  @Test
  void acceptsValidValues() {
    assertThat(
            invalidFields(new Sample("a12345", "2026-1", "3F2504E0-4F89-41D3-9A0C-0305E82C3301")))
        .isEmpty();
  }

  @Test
  void acceptsNulls() {
    assertThat(invalidFields(new Sample(null, null, null))).isEmpty();
  }

  @Test
  void rejectsInvalidValues() {
    assertThat(invalidFields(new Sample("A-1", "2026-4", "3f2504e0-4f89-11d3-9a0c-0305e82c3301")))
        .containsExactlyInAnyOrder("matricula", "period", "deviceId");
  }

  @Test
  void deviceIdRequiresVariantBits() {
    assertThat(InputValidators.isValidDeviceId("3f2504e0-4f89-41d3-ca0c-0305e82c3301")).isFalse();
  }

  @Test
  void periodMessageIsSpanish() {
    var violations = validator.validate(new Sample("A1234", "26-1", null));
    assertThat(violations)
        .extracting(ConstraintViolation::getMessage)
        .containsExactly("Debe tener formato AAAA-N");
  }

  @Test
  void normalizeRejectsInvalid() {
    assertThatThrownBy(() -> InputValidators.normalizeMatricula("ab"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(InputValidators.normalizeMatricula("ab12")).isEqualTo("AB12");
  }
}
