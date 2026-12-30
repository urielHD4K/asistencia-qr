package com.urielhernandez.asistenciaqr.util;

import java.util.Arrays;

/** HMAC key used to sign QR tokens. Holds at least {@value #MIN_BYTES} bytes. */
public final class QrSigningKey {

  /** Minimum key length in bytes (256 bits). */
  public static final int MIN_BYTES = 32;

  private final byte[] bytes;

  /**
   * Creates the key.
   *
   * @param bytes raw key material
   * @throws IllegalArgumentException if shorter than {@value #MIN_BYTES} bytes
   */
  public QrSigningKey(byte[] bytes) {
    if (bytes == null || bytes.length < MIN_BYTES) {
      throw new IllegalArgumentException(
          "La clave de firma del QR debe tener al menos " + MIN_BYTES + " bytes");
    }
    this.bytes = bytes.clone();
  }

  /**
   * Returns a copy of the key material.
   *
   * @return key bytes
   */
  public byte[] bytes() {
    return Arrays.copyOf(bytes, bytes.length);
  }

  @Override
  public String toString() {
    return "QrSigningKey[****]";
  }
}
