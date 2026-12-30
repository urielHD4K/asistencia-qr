package com.urielhernandez.asistenciaqr.domain;

/**
 * Signed content of a QR token.
 *
 * @param v format version
 * @param sid session id (ULID)
 * @param gid group id (ULID)
 * @param sat session start, epoch seconds
 * @param exp expiration, epoch seconds
 */
public record QrTokenPayload(int v, String sid, String gid, long sat, long exp) {

  /** Current token format version. */
  public static final int CURRENT_VERSION = 1;
}
