package com.urielhernandez.asistenciaqr.domain;

import java.time.Instant;

/**
 * Carga de CSV pendiente de procesar.
 *
 * @param groupId id del grupo
 * @param uploadId id de la carga
 * @param s3Key clave del objeto en S3
 * @param expiresAt instante en que el ítem expira por TTL
 */
public record CsvUpload(String groupId, String uploadId, String s3Key, Instant expiresAt) {}
