package com.urielhernandez.asistenciaqr.util;

import com.fasterxml.jackson.core.JsonStreamContext;
import java.util.Set;
import java.util.regex.Pattern;
import net.logstash.logback.mask.ValueMasker;

/**
 * Enmascara datos sensibles en los mensajes de log (requisito 11.3).
 *
 * <p>Reglas, aplicadas en este orden:
 *
 * <ol>
 *   <li>Correos: se reemplazan por {@code [EMAIL]}.
 *   <li>Token_QR: dos segmentos base64url de al menos 16 caracteres separados por un punto; se
 *       reemplazan por {@code [TOKEN]}. El mínimo evita tocar nombres como {@code logger.name}.
 *   <li>UUID (Id_Dispositivo): se reemplaza por {@code [DEVICE]}.
 *   <li>Matrículas: una cadena alfanumérica de 4 a 20 caracteres es indistinguible de una palabra,
 *       así que solo se enmascara cuando sigue a una clave conocida ({@code matricula} o {@code
 *       studentId}, con {@code =} o {@code :}, con o sin comillas JSON). Se conservan los dos
 *       últimos caracteres: {@code matricula=***34}.
 *   <li>IPv4 (4 octetos 0-255) e IPv6: se reemplazan por {@code [IP]}. Cubre la linea de acceso de
 *       {@code LambdaContainerHandler}; API Gateway conserva la IP en su propio log de acceso.
 * </ol>
 *
 * <p>No se enmascaran los campos {@code requestId}, {@code path}, {@code logger}, {@code level} ni
 * {@code timestamp}: el awsRequestId es un UUID y la regla de dispositivo lo destruiria.
 *
 * <p>Se usa en {@code logback-spring.xml} como {@link ValueMasker} del {@code
 * MaskingJsonGeneratorDecorator}, por lo que se aplica al campo {@code message} y a cualquier otro
 * valor de texto del JSON.
 */
public final class SensitiveDataMasker implements ValueMasker {

  private static final Pattern EMAIL =
      Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");
  private static final Pattern TOKEN =
      Pattern.compile("(?<![A-Za-z0-9_-])[A-Za-z0-9_-]{16,}\\.[A-Za-z0-9_-]{16,}(?![A-Za-z0-9_-])");
  private static final Pattern UUID =
      Pattern.compile(
          "(?<![0-9A-Fa-f])[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-"
              + "[0-9A-Fa-f]{12}(?![0-9A-Fa-f])");
  private static final String H = "[0-9A-Fa-f]{1,4}";
  private static final Pattern IPV4 =
      Pattern.compile(
          "(?<![\\w.])(?:(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}"
              + "(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?!\\w|\\.\\d)");

  /**
   * IPv6 completa (8 grupos) o comprimida (con {@code ::}); las horas {@code 12:30:45} no casan.
   */
  private static final Pattern IPV6 =
      Pattern.compile(
          "(?<![\\w:.])(?:(?:"
              + H
              + ":){7}"
              + H
              + "|(?:"
              + H
              + ":){1,7}:(?:"
              + H
              + "(?::"
              + H
              + "){0,6})?"
              + "|::(?:"
              + H
              + "(?::"
              + H
              + "){0,6})?)(?![\\w:])");

  /** Campos del JSON que nunca se enmascaran: son metadatos tecnicos, no datos del usuario. */
  private static final Set<String> UNMASKED_FIELDS =
      Set.of("requestId", "path", "logger", "level", "timestamp");

  private static final Pattern MATRICULA =
      Pattern.compile(
          "(?i)(\"?\\b(?:matricula|studentId)\"?\\s*[:=]\\s*\"?)"
              + "([A-Za-z0-9]{2,18})([A-Za-z0-9]{2})(?![A-Za-z0-9])");

  /** Aplica las reglas de enmascarado; devuelve {@code null} o la cadena vacía sin cambios. */
  public static String mask(String input) {
    if (input == null || input.isEmpty()) {
      return input;
    }
    String out = EMAIL.matcher(input).replaceAll("[EMAIL]");
    out = TOKEN.matcher(out).replaceAll("[TOKEN]");
    out = UUID.matcher(out).replaceAll("[DEVICE]");
    out = IPV6.matcher(out).replaceAll("[IP]");
    out = IPV4.matcher(out).replaceAll("[IP]");
    return MATRICULA.matcher(out).replaceAll("$1***$3");
  }

  @Override
  public Object mask(JsonStreamContext context, Object value) {
    if (context != null && UNMASKED_FIELDS.contains(context.getCurrentName())) {
      return null;
    }
    if (value instanceof CharSequence text) {
      String masked = mask(text.toString());
      return masked.contentEquals(text) ? null : masked;
    }
    return null;
  }
}
