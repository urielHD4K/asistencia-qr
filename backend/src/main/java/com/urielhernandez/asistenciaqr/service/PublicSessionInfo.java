package com.urielhernandez.asistenciaqr.service;

import java.time.Instant;

/**
 * Datos públicos de una sesión abierta.
 *
 * @param groupName nombre del grupo
 * @param endsAt fin de la sesión
 */
public record PublicSessionInfo(String groupName, Instant endsAt) {}
