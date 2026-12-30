package com.urielhernandez.asistenciaqr.service;

import java.time.Instant;

/**
 * QR vigente de una sesión abierta con el estado en vivo.
 *
 * @param token Token_QR firmado
 * @param url URL de la Página_Registro que codifica el QR
 * @param pngBase64 imagen PNG del QR en base64
 * @param expiresAt vencimiento del token
 * @param sessionEndsAt fin programado de la sesión
 * @param attendeeCount asistentes registrados
 * @param blockedAttempts intentos bloqueados por dispositivo ya usado
 */
public record QrTicket(
    String token,
    String url,
    String pngBase64,
    Instant expiresAt,
    Instant sessionEndsAt,
    int attendeeCount,
    int blockedAttempts) {}
