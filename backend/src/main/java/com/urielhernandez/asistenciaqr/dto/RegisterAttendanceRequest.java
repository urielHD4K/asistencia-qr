package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.dto.validation.DeviceId;
import com.urielhernandez.asistenciaqr.dto.validation.Matricula;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Registro de asistencia desde la Página_Registro.
 *
 * @param token Token_QR escaneado, hasta 512 caracteres
 * @param matricula matrícula del alumno
 * @param deviceId Id_Dispositivo, UUID v4
 */
public record RegisterAttendanceRequest(
    @NotBlank @Size(max = 512) String token,
    @NotNull @Matricula String matricula,
    @NotNull @DeviceId String deviceId) {}
