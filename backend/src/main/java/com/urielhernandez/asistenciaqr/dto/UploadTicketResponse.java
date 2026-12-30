package com.urielhernandez.asistenciaqr.dto;

import java.time.Instant;

/**
 * URL prefirmada para subir un CSV (requisito 4.1).
 *
 * @param uploadId id de la carga
 * @param uploadUrl URL PUT prefirmada
 * @param expiresAt vencimiento de la URL
 * @param maxBytes tamaño máximo aceptado
 */
public record UploadTicketResponse(
    String uploadId, String uploadUrl, Instant expiresAt, long maxBytes) {}
