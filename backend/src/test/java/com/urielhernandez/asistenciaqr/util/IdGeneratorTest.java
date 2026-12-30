package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class IdGeneratorTest {

  @Test
  void generatesValidUniqueUlids() {
    IdGenerator generator = new IdGenerator(Clock.systemUTC());
    String a = generator.newId();
    String b = generator.newId();
    assertThat(IdGenerator.isValid(a)).isTrue();
    assertThat(a).hasSize(26).isNotEqualTo(b);
  }

  @Test
  void timePrefixIsOrderedAndEncodesEpoch() {
    Clock early = Clock.fixed(Instant.ofEpochMilli(1_000), ZoneOffset.UTC);
    Clock late = Clock.fixed(Instant.ofEpochMilli(2_000), ZoneOffset.UTC);
    String first = new IdGenerator(early).newId();
    String second = new IdGenerator(late).newId();
    assertThat(first.substring(0, 10)).isEqualTo("00000000Z8");
    assertThat(first.compareTo(second)).isNegative();
  }

  @Test
  void rejectsInvalidValues() {
    assertThat(IdGenerator.isValid(null)).isFalse();
    assertThat(IdGenerator.isValid("short")).isFalse();
    assertThat(IdGenerator.isValid("8ZZZZZZZZZZZZZZZZZZZZZZZZZ")).isFalse();
  }
}
