package com.urielhernandez.asistenciaqr.dto;

import com.urielhernandez.asistenciaqr.dto.validation.Matricula;
import com.urielhernandez.asistenciaqr.dto.validation.StudentName;
import com.urielhernandez.asistenciaqr.util.InputValidators;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Alta individual de un alumno en un grupo.
 *
 * @param matricula de 4 a 20 caracteres alfanuméricos
 * @param name nombre completo, de 2 a 120 caracteres tras trim
 * @param email correo obligatorio con formato válido y hasta 254 caracteres
 */
public record AddStudentRequest(
    @NotNull @Matricula String matricula,
    @NotNull @StudentName String name,
    @NotBlank @Email @Size(max = InputValidators.EMAIL_MAX_LENGTH) String email) {}
