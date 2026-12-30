package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import java.time.Instant;

/**
 * Sesión_Clase expuesta al profesor.
 *
 * @param id ULID de la sesión
 * @param startedAt inicio
 * @param endsAt fin programado
 * @param durationMinutes duración en minutos
 * @param lateThresholdMinutes umbral de retardo en minutos
 * @param status estado efectivo al momento de responder
 * @param closedAt cierre manual, o {@code null}
 * @param blockedAttempts intentos bloqueados por dispositivo ya usado
 */
public record ClassSessionResponse(
    String id,
    Instant startedAt,
    Instant endsAt,
    int durationMinutes,
    int lateThresholdMinutes,
    SessionStatus status,
    Instant closedAt,
    int blockedAttempts) {}
