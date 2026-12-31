package com.urielhernandez.asistenciaqr.dto;

import java.time.Instant;

/**
 * Estado público de la API.
 *
 * @param status siempre {@code ok} si la API responde
 * @param service nombre del servicio
 * @param version versión desplegada
 * @param time hora del servidor en UTC
 */
public record HealthResponse(String status, String service, String version, Instant time) {}
