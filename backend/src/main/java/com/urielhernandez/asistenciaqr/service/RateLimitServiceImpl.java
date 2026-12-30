package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.repository.RateLimitRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Implementación de {@link RateLimitService} con contadores por minuto en DynamoDB. */
@Service
public class RateLimitServiceImpl implements RateLimitService {
  static final String UNKNOWN_IP = "unknown";

  private final RateLimitRepository repository;
  private final Clock clock;
  private final int perMinute;

  /**
   * Crea el servicio.
   *
   * @param repository repositorio de contadores
   * @param clock reloj
   * @param perMinute intentos permitidos por IP y minuto
   */
  public RateLimitServiceImpl(
      RateLimitRepository repository,
      Clock clock,
      @Value("${app.rate-limit.per-minute:10}") int perMinute) {
    this.repository = repository;
    this.clock = clock;
    this.perMinute = perMinute;
  }

  @Override
  public void check(String clientIp) {
    String ip = clientIp == null || clientIp.isBlank() ? UNKNOWN_IP : clientIp.trim();
    long epochMinute = Math.floorDiv(clock.instant().getEpochSecond(), 60L);
    long count = repository.increment(sha256Hex(ip), epochMinute);
    if (count > perMinute) {
      throw new RateLimitExceededException();
    }
  }

  static String sha256Hex(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 no disponible", e);
    }
  }
}
