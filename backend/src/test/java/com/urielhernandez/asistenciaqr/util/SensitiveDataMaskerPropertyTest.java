package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class SensitiveDataMaskerPropertyTest {

  /** Un fragmento con su texto original, su forma enmascarada esperada y el valor secreto. */
  record Piece(String original, String expected, String secret) {}

  /** Feature: asistencia-qr, Property 17. **Validates: Requirements 11.3** */
  @Property(tries = 200)
  @Label("Feature: asistencia-qr, Property 17: Enmascaramiento de datos sensibles")
  void masksSensitiveValuesAndKeepsTheRest(@ForAll("messages") List<Piece> pieces) {
    String input = String.join(" ", pieces.stream().map(Piece::original).toList());
    String expected = String.join(" ", pieces.stream().map(Piece::expected).toList());

    String output = SensitiveDataMasker.mask(input);

    assertThat(output).isEqualTo(expected);
    for (Piece p : pieces) {
      if (p.secret() != null) {
        assertThat(output).doesNotContain(p.secret());
      }
    }
  }

  @Provide
  Arbitrary<List<Piece>> messages() {
    return Arbitraries.oneOf(
            filler(), filler(), email(), token(), device(), matricula(), ipv4(), ipv6())
        .list()
        .ofMinSize(1)
        .ofMaxSize(12);
  }

  private Arbitrary<Piece> filler() {
    return Arbitraries.strings()
        .withChars("abcdefghijklmnñopqrstuvwxyzáé,;()")
        .ofMinLength(1)
        .ofMaxLength(10)
        .map(s -> new Piece(s, s, null));
  }

  private Arbitrary<Piece> email() {
    Arbitrary<String> part = Arbitraries.strings().alpha().numeric().ofMinLength(2).ofMaxLength(12);
    return Combinators.combine(part, part)
        .as((l, d) -> l + "@" + d + ".com")
        .map(e -> new Piece(e, "[EMAIL]", e));
  }

  private Arbitrary<Piece> token() {
    Arbitrary<String> seg =
        Arbitraries.strings().alpha().numeric().withChars('-', '_').ofMinLength(16).ofMaxLength(48);
    return Combinators.combine(seg, seg)
        .as((a, b) -> a + "." + b)
        .map(t -> new Piece(t, "[TOKEN]", t));
  }

  private Arbitrary<Piece> device() {
    return Arbitraries.randomValue(r -> new UUID(r.nextLong(), r.nextLong()).toString())
        .map(u -> new Piece(u, "[DEVICE]", u));
  }

  private Arbitrary<Piece> ipv4() {
    Arbitrary<Integer> octet = Arbitraries.integers().between(0, 255);
    return Combinators.combine(octet, octet, octet, octet)
        .as((a, b, c, d) -> a + "." + b + "." + c + "." + d)
        .map(ip -> new Piece(ip, "[IP]", ip));
  }

  private Arbitrary<Piece> ipv6() {
    Arbitrary<String> group = Arbitraries.integers().between(0, 0xffff).map(Integer::toHexString);
    Arbitrary<String> full = group.list().ofSize(8).map(g -> String.join(":", g));
    Arbitrary<String> compressed = Combinators.combine(group, group).as((a, b) -> a + "::" + b);
    return Arbitraries.oneOf(full, compressed, Arbitraries.just("::1"))
        .map(ip -> new Piece(ip, "[IP]", ip));
  }

  private Arbitrary<Piece> matricula() {
    Arbitrary<String> value =
        Arbitraries.strings().alpha().numeric().ofMinLength(4).ofMaxLength(20);
    Arbitrary<String> key = Arbitraries.of("matricula=", "studentId=", "\"matricula\":\"");
    return Combinators.combine(key, value)
        .as(
            (k, v) -> {
              String suffix = k.endsWith("\"") ? "\"" : "";
              String masked = k + "***" + v.substring(v.length() - 2) + suffix;
              return new Piece(k + v + suffix, masked, k + v);
            });
  }
}
