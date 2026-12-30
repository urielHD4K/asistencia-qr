package com.urielhernandez.asistenciaqr.dto;

import java.time.Instant;

/**
 * Reporte generado (requisito 9.4).
 *
 * @param url URL de descarga prefirmada
 * @param expiresAt vencimiento de la URL
 * @param fileName nombre del archivo
 */
public record ReportResponse(String url, Instant expiresAt, String fileName) {}
