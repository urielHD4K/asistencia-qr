package com.urielhernandez.asistenciaqr.mapper;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.dto.StudentResponse;
import java.util.List;
import org.mapstruct.Mapper;

/** Convierte inscripciones de dominio a DTO de alumno. */
@Mapper
public interface StudentMapper {
  /**
   * Convierte una inscripción.
   *
   * @param enrollment inscripción
   * @return el DTO
   */
  StudentResponse toResponse(Enrollment enrollment);

  /**
   * Convierte una lista conservando el orden.
   *
   * @param enrollments inscripciones
   * @return los DTO
   */
  List<StudentResponse> toResponses(List<Enrollment> enrollments);
}
