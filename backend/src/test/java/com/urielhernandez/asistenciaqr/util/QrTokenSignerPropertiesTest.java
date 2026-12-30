package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.QrTokenPayload;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class QrTokenSignerPropertiesTest {

  private static final String ALPHABET =
      "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
  private static final Instant FIXED = Instant.parse("2026-12-29T15:00:00Z");

  private static QrTokenSigner signer(byte[] key) {
    return new QrTokenSigner(new QrSigningKey(key), Clock.fixed(FIXED, ZoneOffset.UTC));
  }

  private static final QrTokenSigner SIGNER = signer(new byte[32]);

  @Provide
  Arbitrary<QrTokenPayload> payloads() {
    Arbitrary<String> ulid = Arbitraries.strings().withCharRange('0', 'Z').ofLength(26);
    Arbitrary<Long> sat = Arbitraries.longs().between(1_600_000_000L, 2_000_000_000L);
    Arbitrary<Long> ttl = Arbitraries.longs().between(1, 3_600);
    return Combinators.combine(ulid, ulid, sat, ttl)
        .as((sid, gid, s, t) -> new QrTokenPayload(1, sid, gid, s, s + t));
  }

  @Provide
  Arbitrary<byte[]> keys() {
    return Arbitraries.bytes().array(byte[].class).ofMinSize(32).ofMaxSize(64);
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 1: Round trip del Token_QR")
  void roundTrip(
      @ForAll("payloads") QrTokenPayload payload, @ForAll @LongRange(min = 1) long before) {
    long offset = Math.min(before, payload.exp() - 1);
    Instant now = Instant.ofEpochSecond(payload.exp() - offset);
    assertThat(SIGNER.verify(SIGNER.sign(payload), now)).isEqualTo(payload);
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 2: Integridad y expiración del Token_QR - alteraciones")
  void tamperedTokenIsRejected(
      @ForAll("payloads") QrTokenPayload payload,
      @ForAll @Size(min = 1, max = 5) List<@IntRange(min = 0, max = 10_000) Integer> positions,
      @ForAll @Size(min = 5, max = 5) List<@IntRange(min = 1, max = 63) Integer> shifts) {
    String token = SIGNER.sign(payload);
    char[] chars = token.toCharArray();
    for (int i = 0; i < positions.size(); i++) {
      int pos = positions.get(i) % chars.length;
      if (chars[pos] == '.') {
        chars[pos] = 'A';
      } else {
        int idx = ALPHABET.indexOf(chars[pos]);
        chars[pos] = ALPHABET.charAt((idx + shifts.get(i)) % ALPHABET.length());
      }
    }
    String tampered = new String(chars);
    if (tampered.equals(token)) {
      return; // later shifts undid earlier ones on the same position
    }
    Instant now = Instant.ofEpochSecond(payload.exp() - 1);
    assertThatThrownBy(() -> SIGNER.verify(tampered, now))
        .isInstanceOf(QrTokenExpiredException.class);
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 2: Integridad y expiración del Token_QR - otra clave")
  void otherKeyIsRejected(
      @ForAll("payloads") QrTokenPayload payload,
      @ForAll("keys") byte[] keyA,
      @ForAll("keys") byte[] keyB) {
    if (java.util.Arrays.equals(keyA, keyB)) {
      return;
    }
    String token = signer(keyA).sign(payload);
    Instant now = Instant.ofEpochSecond(payload.exp() - 1);
    assertThatThrownBy(() -> signer(keyB).verify(token, now))
        .isInstanceOf(QrTokenExpiredException.class);
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 2: Integridad y expiración del Token_QR - expiración")
  void expiredTokenIsRejected(
      @ForAll("payloads") QrTokenPayload payload,
      @ForAll @LongRange(min = 0, max = 1_000_000) long after) {
    String token = SIGNER.sign(payload);
    Instant now = Instant.ofEpochSecond(payload.exp() + after);
    assertThatThrownBy(() -> SIGNER.verify(token, now)).isInstanceOf(QrTokenExpiredException.class);
  }

  @Test
  void issueExpiresThirtySecondsFromClock() {
    String token = SIGNER.issue("S", "G", FIXED.minusSeconds(60));
    QrTokenPayload p = SIGNER.verify(token, FIXED);
    assertThat(p.exp()).isEqualTo(FIXED.getEpochSecond() + 30);
    assertThat(p.sat()).isEqualTo(FIXED.getEpochSecond() - 60);
    assertThatThrownBy(() -> SIGNER.verify(token, FIXED.plusSeconds(30)))
        .isInstanceOf(QrTokenExpiredException.class);
  }

  @Test
  void malformedTokensAreRejected() {
    for (String t : new String[] {null, "", "abc", ".abc", "abc.", "a.b.c", "%%%.###"}) {
      assertThatThrownBy(() -> SIGNER.verify(t, FIXED)).isInstanceOf(QrTokenExpiredException.class);
    }
  }

  @Test
  void shortKeyFailsStartup() {
    assertThatThrownBy(() -> new QrSigningKey(new byte[31]))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
