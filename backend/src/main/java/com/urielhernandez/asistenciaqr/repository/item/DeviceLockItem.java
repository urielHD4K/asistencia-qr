package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.repository.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/**
 * Ítem {@code SESSION#sid / DEVICE#sha256(deviceId)}: el dispositivo ya registró a la matrícula
 * guardada en la sesión. Solo guarda el hash del identificador y expira un día después del fin de
 * la sesión.
 */
@DynamoDbBean
public class DeviceLockItem extends BaseItem {

  /** Tiempo que se conserva el candado después del fin de la sesión. */
  public static final Duration RETENTION = Duration.ofDays(1);

  private String matricula;

  /**
   * Construye el candado.
   *
   * @param sessionId id de la sesión
   * @param deviceId identificador del dispositivo
   * @param matricula matrícula registrada desde el dispositivo
   * @param sessionEndsAt fin de la sesión
   * @return ítem con claves y TTL
   */
  public static DeviceLockItem of(
      String sessionId, UUID deviceId, String matricula, Instant sessionEndsAt) {
    DeviceLockItem item = new DeviceLockItem();
    item.setPk(Keys.session(sessionId));
    item.setSk(Keys.device(hash(deviceId)));
    item.setMatricula(matricula);
    item.setExpiresAt(sessionEndsAt.plus(RETENTION).getEpochSecond());
    return item;
  }

  /**
   * SHA-256 en hexadecimal del UUID en minúsculas.
   *
   * @param deviceId identificador del dispositivo
   * @return hash hexadecimal de 64 caracteres
   */
  public static String hash(UUID deviceId) {
    try {
      byte[] raw = deviceId.toString().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw);
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 no disponible", e);
    }
  }

  public String getMatricula() {
    return matricula;
  }

  public void setMatricula(String matricula) {
    this.matricula = matricula;
  }
}
