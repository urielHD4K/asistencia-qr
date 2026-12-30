package com.urielhernandez.asistenciaqr.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class KeysTest {

  @Test
  void buildsPrefixedKeys() {
    assertThat(Keys.teacher("abc")).isEqualTo("TEACHER#abc");
    assertThat(Keys.group("G1")).isEqualTo("GROUP#G1");
    assertThat(Keys.student("A123")).isEqualTo("STUDENT#A123");
    assertThat(Keys.session("S1")).isEqualTo("SESSION#S1");
    assertThat(Keys.device("h")).isEqualTo("DEVICE#h");
    assertThat(Keys.attendance("S1")).isEqualTo("ATT#S1");
    assertThat(Keys.rate("h")).isEqualTo("RATE#h");
    assertThat(Keys.upload("U1")).isEqualTo("UPLOAD#U1");
    assertThat(Keys.PROFILE).isEqualTo("PROFILE");
    assertThat(Keys.OPEN_SESSION).isEqualTo("OPEN_SESSION");
  }

  @Test
  void groupNameKeyUsesNormalizedName() {
    assertThat(Keys.groupName("2026-1", "  Álgebra   Lineal Ñ "))
        .isEqualTo("GROUPNAME#2026-1#algebra lineal n");
  }

  @Test
  void normalizationIgnoresCaseAccentsAndOuterSpaces() {
    assertThat(Keys.normalizeName("Programación")).isEqualTo(Keys.normalizeName(" PROGRAMACION "));
    assertThat(Keys.normalizeName("Física")).isNotEqualTo(Keys.normalizeName("Fisica 2"));
  }

  @Test
  void sessionSortKeyRoundTripsSid() {
    String sk = Keys.sessionSort("2026-01-10T15:00:00Z", "01HZXYZ");
    assertThat(sk).isEqualTo("SESSION#2026-01-10T15:00:00Z#01HZXYZ");
    assertThat(Keys.sidFromSessionSort(sk)).isEqualTo("01HZXYZ");
    assertThatThrownBy(() -> Keys.sidFromSessionSort("GROUP#x"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
