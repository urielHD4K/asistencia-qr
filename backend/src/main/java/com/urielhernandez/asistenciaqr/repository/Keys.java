package com.urielhernandez.asistenciaqr.repository;

import java.text.Normalizer;
import java.util.Locale;

/** Prefijos y constructores de claves del diseño single-table (ver design.md, Data Models). */
public final class Keys {

  public static final String TEACHER = "TEACHER#";
  public static final String GROUP = "GROUP#";
  public static final String GROUP_NAME = "GROUPNAME#";
  public static final String STUDENT = "STUDENT#";
  public static final String PROFILE = "PROFILE";
  public static final String SESSION = "SESSION#";
  public static final String OPEN_SESSION = "OPEN_SESSION";
  public static final String DEVICE = "DEVICE#";
  public static final String ATTENDANCE = "ATT#";
  public static final String RATE = "RATE#";
  public static final String RATE_IP = "IP#";
  public static final String RATE_DEVICE = "DEV#";
  public static final String UPLOAD = "UPLOAD#";

  private Keys() {}

  /** Clave {@code TEACHER#sub}. */
  public static String teacher(String sub) {
    return TEACHER + sub;
  }

  /** Clave {@code GROUP#gid}. */
  public static String group(String gid) {
    return GROUP + gid;
  }

  /** Clave {@code GROUPNAME#periodo#nombreNormalizado}. */
  public static String groupName(String period, String name) {
    return GROUP_NAME + period + "#" + normalizeName(name);
  }

  /** Clave {@code STUDENT#matricula}. */
  public static String student(String matricula) {
    return STUDENT + matricula;
  }

  /** Clave {@code SESSION#sid} (PK de registros y candados de dispositivo). */
  public static String session(String sid) {
    return SESSION + sid;
  }

  /** SK de una sesión: {@code SESSION#startedAt#sid}, con startedAt en ISO-8601 UTC. */
  public static String sessionSort(String startedAt, String sid) {
    return SESSION + startedAt + "#" + sid;
  }

  /**
   * Extrae el sid de una SK {@code SESSION#startedAt#sid}.
   *
   * @param sortKey SK de una sesión
   * @return el sid
   */
  public static String sidFromSessionSort(String sortKey) {
    if (sortKey == null || !sortKey.startsWith(SESSION)) {
      throw new IllegalArgumentException("SK de sesión inválida");
    }
    return sortKey.substring(sortKey.lastIndexOf('#') + 1);
  }

  /** Clave {@code DEVICE#hash}. */
  public static String device(String deviceHash) {
    return DEVICE + deviceHash;
  }

  /** Clave {@code ATT#sid}. */
  public static String attendance(String sid) {
    return ATTENDANCE + sid;
  }

  /** Clave {@code RATE#subject}, donde subject es {@code IP#hash} o {@code DEV#hash}. */
  public static String rate(String subject) {
    return RATE + subject;
  }

  /** Clave {@code UPLOAD#uploadId}. */
  public static String upload(String uploadId) {
    return UPLOAD + uploadId;
  }

  /**
   * Normaliza un nombre de grupo para el candado de unicidad: trim, espacios internos colapsados,
   * minúsculas y sin acentos.
   *
   * @param name nombre original
   * @return nombre normalizado
   */
  public static String normalizeName(String name) {
    String decomposed = Normalizer.normalize(name.trim(), Normalizer.Form.NFD);
    return decomposed.replaceAll("\\p{M}+", "").replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
  }
}
