package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.regex.Pattern;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 5: Validadores de entrada.
 *
 * <p><b>Validates: Requirements 2.1, 3.1, 10.1</b>
 */
@Label("Feature: asistencia-qr, Property 5: Validadores de entrada")
class InputValidatorsPropertyTest {

  private static final Pattern MATRICULA_RULE = Pattern.compile("^[A-Za-z0-9]{4,20}$");
  private static final Pattern PERIOD_RULE = Pattern.compile("^\\d{4}-[1-3]$");

  @Provide
  Arbitrary<String> matriculaCandidates() {
    Arbitrary<String> valid =
        Arbitraries.strings()
            .withCharRange('a', 'z')
            .withCharRange('A', 'Z')
            .numeric()
            .ofMinLength(4)
            .ofMaxLength(20);
    Arbitrary<String> noisy =
        Arbitraries.strings()
            .withCharRange('a', 'z')
            .numeric()
            .withChars("-_ ñÁ.@")
            .ofMinLength(0)
            .ofMaxLength(25);
    return Arbitraries.oneOf(valid, noisy);
  }

  @Property(tries = 200)
  @Label("matrícula: acepta sii cumple la regla y normaliza a mayúsculas con la misma longitud")
  void matricula(@ForAll("matriculaCandidates") String value) {
    boolean expected = MATRICULA_RULE.matcher(value).matches();
    assertThat(InputValidators.isValidMatricula(value)).isEqualTo(expected);
    if (expected) {
      String normalized = InputValidators.normalizeMatricula(value);
      assertThat(normalized).isEqualTo(value.toUpperCase(Locale.ROOT)).hasSameSizeAs(value);
      assertThat(InputValidators.isValidMatricula(normalized)).isTrue();
    }
  }

  @Provide
  Arbitrary<String> paddedText() {
    Arbitrary<String> core =
        Arbitraries.strings().withCharRange('a', 'z').withChars("áéñÑ ,'").ofMaxLength(130);
    Arbitrary<String> pad = Arbitraries.strings().withChars(" \t").ofMaxLength(3);
    return Combinators.combine(pad, core, pad).as((l, c, r) -> l + c + r);
  }

  @Property(tries = 200)
  @Label("nombre de alumno: 2 a 120 caracteres tras trim")
  void studentName(@ForAll("paddedText") String value) {
    int len = value.trim().length();
    assertThat(InputValidators.isValidStudentName(value)).isEqualTo(len >= 2 && len <= 120);
  }

  @Property(tries = 200)
  @Label("nombre y materia de grupo: 3 a 80 caracteres tras trim")
  void groupText(@ForAll("paddedText") String value) {
    int len = value.trim().length();
    assertThat(InputValidators.isValidGroupText(value)).isEqualTo(len >= 3 && len <= 80);
  }

  @Provide
  Arbitrary<String> periodCandidates() {
    Arbitrary<String> year = Arbitraries.strings().numeric().ofMinLength(3).ofMaxLength(5);
    Arbitrary<String> sep = Arbitraries.of("-", "_", "", "/");
    Arbitrary<String> term = Arbitraries.of("0", "1", "2", "3", "4", "12", "a");
    return Combinators.combine(year, sep, term).as((y, s, t) -> y + s + t);
  }

  @Property(tries = 200)
  @Label("periodo: formato AAAA-N con N en 1..3")
  void period(@ForAll("periodCandidates") String value) {
    assertThat(InputValidators.isValidPeriod(value))
        .isEqualTo(PERIOD_RULE.matcher(value).matches());
  }

  @Provide
  Arbitrary<String> validEmails() {
    Arbitrary<String> local =
        Arbitraries.strings()
            .withCharRange('a', 'z')
            .numeric()
            .withChars("_+")
            .ofMinLength(1)
            .ofMaxLength(64);
    Arbitrary<String> label =
        Arbitraries.strings().withCharRange('a', 'z').numeric().ofMinLength(1).ofMaxLength(20);
    Arbitrary<String> tld = Arbitraries.strings().withCharRange('a', 'z').ofLength(3);
    return Combinators.combine(local, label, tld).as((l, d, t) -> l + "@" + d + "." + t);
  }

  @Property(tries = 100)
  @Label("correo: acepta correos bien formados de hasta 254 caracteres")
  void validEmail(@ForAll("validEmails") String value) {
    assertThat(InputValidators.isValidEmail(value)).isTrue();
  }

  @Property(tries = 100)
  @Label("correo: rechaza sin @, con espacios o de más de 254 caracteres")
  void invalidEmail(@ForAll("validEmails") String value) {
    assertThat(InputValidators.isValidEmail(value.replace("@", ""))).isFalse();
    assertThat(InputValidators.isValidEmail(value.replace("@", " @"))).isFalse();
    String tooLong = "a".repeat(255 - value.length() + 1) + value;
    assertThat(InputValidators.isValidEmail(tooLong)).isFalse();
  }
}
