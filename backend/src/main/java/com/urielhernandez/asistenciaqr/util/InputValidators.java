package com.urielhernandez.asistenciaqr.util;

import java.util.Locale;
import java.util.regex.Pattern;

/** Validadores puros de entrada según la tabla "Reglas de validación" del diseño. */
public final class InputValidators {

  public static final int EMAIL_MAX_LENGTH = 254;

  private static final Pattern MATRICULA = Pattern.compile("^[A-Za-z0-9]{4,20}$");
  private static final Pattern PERIOD = Pattern.compile("^\\d{4}-[1-3]$");
  private static final Pattern DEVICE_ID =
      Pattern.compile(
          "^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern EMAIL =
      Pattern.compile(
          "^[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(\\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*"
              + "@[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?"
              + "(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+$");

  private InputValidators() {}

  /** Indica si la matrícula tiene de 4 a 20 caracteres alfanuméricos. */
  public static boolean isValidMatricula(String value) {
    return value != null && MATRICULA.matcher(value).matches();
  }

  /** Normaliza una matrícula válida a mayúsculas; lanza si no es válida. */
  public static String normalizeMatricula(String value) {
    if (!isValidMatricula(value)) {
      throw new IllegalArgumentException("Matrícula inválida");
    }
    return value.toUpperCase(Locale.ROOT);
  }

  /** Indica si el nombre tiene de 2 a 120 caracteres tras trim. */
  public static boolean isValidStudentName(String value) {
    return lengthAfterTrimBetween(value, 2, 120);
  }

  /** Indica si el correo es sintácticamente válido y no excede {@link #EMAIL_MAX_LENGTH}. */
  public static boolean isValidEmail(String value) {
    return value != null && value.length() <= EMAIL_MAX_LENGTH && EMAIL.matcher(value).matches();
  }

  /** Nombre o materia de grupo: 3 a 80 caracteres tras trim. */
  public static boolean isValidGroupText(String value) {
    return lengthAfterTrimBetween(value, 3, 80);
  }

  /** Indica si el periodo tiene el formato {@code AAAA-N} con N de 1 a 3. */
  public static boolean isValidPeriod(String value) {
    return value != null && PERIOD.matcher(value).matches();
  }

  /** Indica si el identificador de dispositivo es un UUID v4. */
  public static boolean isValidDeviceId(String value) {
    return value != null && DEVICE_ID.matcher(value).matches();
  }

  private static boolean lengthAfterTrimBetween(String value, int min, int max) {
    if (value == null) {
      return false;
    }
    int length = value.trim().length();
    return length >= min && length <= max;
  }
}
