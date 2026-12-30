package com.urielhernandez.asistenciaqr.dto.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.dto.StartSessionRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.lifecycle.AfterContainer;
import org.junit.jupiter.api.Test;

class SessionParamsValidatorPropertyTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterContainer
  static void close() {
    FACTORY.close();
  }

  /** Propiedad 4. **Validates: Requirements 5.3** */
  @Property(tries = 300)
  @Label("Feature: asistencia-qr, Property 4: Validación de parámetros de sesión")
  void acceptedIffWithinRange(
      @ForAll @IntRange(min = -5, max = 40) int d, @ForAll @IntRange(min = -5, max = 40) int t) {
    boolean expected = d >= 1 && d <= 30 && t >= 0 && t < d;
    assertThat(VALIDATOR.validate(new StartSessionRequest(d, t)).isEmpty()).isEqualTo(expected);
  }

  @Test
  void nullsUseDefaults() {
    StartSessionRequest req = new StartSessionRequest(null, null);
    assertThat(VALIDATOR.validate(req)).isEmpty();
    assertThat(req.withDefaults()).isEqualTo(new StartSessionRequest(5, 3));
    // con duración 2, el retardo por defecto (3) no es válido
    assertThat(VALIDATOR.validate(new StartSessionRequest(2, null))).isNotEmpty();
  }
}
