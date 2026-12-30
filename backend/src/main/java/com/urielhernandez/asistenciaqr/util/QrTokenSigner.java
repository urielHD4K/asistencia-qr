package com.urielhernandez.asistenciaqr.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.urielhernandez.asistenciaqr.domain.QrTokenPayload;
import com.urielhernandez.asistenciaqr.exception.QrTokenExpiredException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Signs and verifies stateless QR tokens: {@code base64url(json) + "." + base64url(hmac)}.
 * Verification does not touch the database (ADR 0003).
 */
@Component
public class QrTokenSigner {

  /** Validity of a freshly issued token. */
  public static final Duration TOKEN_TTL = Duration.ofSeconds(30);

  private static final String ALGORITHM = "HmacSHA256";
  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final SecretKeySpec key;
  private final Clock clock;

  /**
   * Creates the signer.
   *
   * @param signingKey HMAC key
   * @param clock clock used to issue tokens
   */
  public QrTokenSigner(QrSigningKey signingKey, Clock clock) {
    this.key = new SecretKeySpec(signingKey.bytes(), ALGORITHM);
    this.clock = clock;
  }

  /**
   * Issues a token for a session that expires {@link #TOKEN_TTL} from now.
   *
   * @param sessionId session id
   * @param groupId group id
   * @param startedAt session start
   * @return signed token
   */
  public String issue(String sessionId, String groupId, Instant startedAt) {
    long exp = clock.instant().plus(TOKEN_TTL).getEpochSecond();
    return sign(
        new QrTokenPayload(
            QrTokenPayload.CURRENT_VERSION, sessionId, groupId, startedAt.getEpochSecond(), exp));
  }

  /**
   * Signs a payload.
   *
   * @param payload content to sign
   * @return signed token
   */
  public String sign(QrTokenPayload payload) {
    try {
      String body = ENCODER.encodeToString(MAPPER.writeValueAsBytes(payload));
      return body + "." + ENCODER.encodeToString(hmac(body));
    } catch (IOException e) {
      throw new IllegalStateException("No se pudo serializar el token QR", e);
    }
  }

  /**
   * Verifies signature, format and expiration.
   *
   * @param token token received from the student
   * @param now current instant
   * @return the decoded payload
   * @throws QrTokenExpiredException if the token is malformed, tampered or expired
   */
  public QrTokenPayload verify(String token, Instant now) {
    if (token == null) {
      throw new QrTokenExpiredException();
    }
    int dot = token.indexOf('.');
    if (dot <= 0 || dot != token.lastIndexOf('.') || dot == token.length() - 1) {
      throw new QrTokenExpiredException();
    }
    String body = token.substring(0, dot);
    String signature = token.substring(dot + 1);
    byte[] provided;
    byte[] json;
    try {
      provided = DECODER.decode(signature);
      json = DECODER.decode(body);
    } catch (IllegalArgumentException e) {
      throw new QrTokenExpiredException();
    }
    // Re-encoding rejects non-canonical base64 variants that decode to the same bytes.
    if (!ENCODER.encodeToString(provided).equals(signature)
        || !ENCODER.encodeToString(json).equals(body)) {
      throw new QrTokenExpiredException();
    }
    if (!MessageDigest.isEqual(hmac(body), provided)) {
      throw new QrTokenExpiredException();
    }
    QrTokenPayload payload;
    try {
      payload = MAPPER.readValue(json, QrTokenPayload.class);
    } catch (IOException e) {
      throw new QrTokenExpiredException();
    }
    if (payload.v() != QrTokenPayload.CURRENT_VERSION
        || payload.sid() == null
        || payload.gid() == null
        || now.getEpochSecond() >= payload.exp()) {
      throw new QrTokenExpiredException();
    }
    return payload;
  }

  private byte[] hmac(String body) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      return mac.doFinal(body.getBytes(StandardCharsets.US_ASCII));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HMAC-SHA256 no disponible", e);
    }
  }
}
