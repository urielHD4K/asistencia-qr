package com.urielhernandez.asistenciaqr.util;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Objects;

/**
 * Genera identificadores ULID: 48 bits de tiempo en milisegundos y 80 bits aleatorios, codificados
 * en 26 caracteres Base32 de Crockford. El orden lexicográfico sigue al temporal.
 */
public final class IdGenerator {

  private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
  private static final int LENGTH = 26;
  private static final int TIME_CHARS = 10;

  private final Clock clock;
  private final SecureRandom random;

  /**
   * Crea un generador.
   *
   * @param clock reloj para la parte temporal
   */
  public IdGenerator(Clock clock) {
    this.clock = Objects.requireNonNull(clock);
    this.random = new SecureRandom();
  }

  /**
   * Genera un ULID nuevo.
   *
   * @return ULID de 26 caracteres
   */
  public String newId() {
    long time = clock.millis();
    char[] out = new char[LENGTH];
    for (int i = TIME_CHARS - 1; i >= 0; i--) {
      out[i] = ALPHABET[(int) (time & 31)];
      time >>>= 5;
    }
    byte[] bytes = new byte[10];
    random.nextBytes(bytes);
    long hi = 0;
    for (int i = 0; i < 5; i++) {
      hi = (hi << 8) | (bytes[i] & 0xFF);
    }
    long lo = 0;
    for (int i = 5; i < 10; i++) {
      lo = (lo << 8) | (bytes[i] & 0xFF);
    }
    for (int i = 0; i < 8; i++) {
      out[TIME_CHARS + 7 - i] = ALPHABET[(int) (hi & 31)];
      hi >>>= 5;
      out[TIME_CHARS + 15 - i] = ALPHABET[(int) (lo & 31)];
      lo >>>= 5;
    }
    return new String(out);
  }

  /**
   * Indica si la cadena tiene formato ULID.
   *
   * @param value cadena a validar
   * @return {@code true} si son 26 caracteres Base32 de Crockford en mayúsculas
   */
  public static boolean isValid(String value) {
    return value != null && value.matches("^[0-7][0-9A-HJKMNP-TV-Z]{25}$");
  }
}
