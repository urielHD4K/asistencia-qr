package com.urielhernandez.asistenciaqr.service;

/**
 * Datos de entrada para crear o actualizar un grupo, ya validados.
 *
 * @param name nombre del grupo
 * @param subject materia
 * @param period periodo {@code AAAA-N}
 */
public record GroupCommand(String name, String subject, String period) {}
