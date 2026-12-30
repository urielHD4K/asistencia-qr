package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.repository.Keys;
import com.urielhernandez.asistenciaqr.repository.RateLimitRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Implementación de {@link RateLimitService} con contadores por minuto en DynamoDB. */
@Service
public class RateLimitServiceImpl implements RateLimitService {
  static final String UNKNOWN_IP = "unknown";

  private final RateLimitRepository repository;
  private final Clock clock;
  private final int perDevicePerMinute;
  private final int perIpPerMinute;

  /**
   * Crea el servicio.
   *
   * @param repository repositorio de contadores
   * @param clock reloj
   * @param perDevicePerMinute intentos permitidos por Id_Dispositivo y minuto
   * @param perIpPerMinute intentos permitidos por IP y minuto
   */
  public RateLimitServiceImpl(
      RateLimitRepository repository,
      Clock clock,
      @Value("${app.rate-limit.per-device-per-minute:10}") int perDevicePerMinute,
      @Value("${app.rate-limit.per-ip-per-minute:300}") int perIpPerMinute) {
    this.repository = repository;
    this.clock = clock;
    this.perDevicePerMinute = perDevicePerMinute;
    this.perIpPerMinute = perIpPerMinute;
  }

  @Override
  public void check(String clientIp, UUID deviceId) {
    long epochMinute = Math.floorDiv(clock.instant().getEpochSecond(), 60L);
    if (deviceId != null) {
      String device = deviceId.toString().toLowerCase(Locale.ROOT);
      long count = repository.increment(Keys.RATE_DEVICE + sha256Hex(device), epochMinute);
      if (count > perDevicePerMinute) {
        throw new RateLimitExceededException();
      }
    }
    String ip = clientIp == null || clientIp.isBlank() ? UNKNOWN_IP : clientIp.trim();
    long count = repository.increment(Keys.RATE_IP + sha256Hex(ip), epochMinute);
    if (count > perIpPerMinute) {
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
