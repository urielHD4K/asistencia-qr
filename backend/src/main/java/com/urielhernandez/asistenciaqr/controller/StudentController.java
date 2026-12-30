package com.urielhernandez.asistenciaqr.controller;

import com.urielhernandez.asistenciaqr.config.CurrentTeacher;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.dto.AddStudentRequest;
import com.urielhernandez.asistenciaqr.dto.StudentResponse;
import com.urielhernandez.asistenciaqr.dto.validation.Matricula;
import com.urielhernandez.asistenciaqr.mapper.StudentMapper;
import com.urielhernandez.asistenciaqr.service.StudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Alumnos de los grupos del profesor autenticado (requisitos 3 y 11.2). */
@RestController
public class StudentController {

  private static final String ULID_MESSAGE = "Debe ser un ULID válido";

  private final StudentService studentService;
  private final StudentMapper studentMapper;

  /**
   * Crea el controlador.
   *
   * @param studentService casos de uso de alumnos
   * @param studentMapper conversión dominio/DTO
   */
  public StudentController(StudentService studentService, StudentMapper studentMapper) {
    this.studentService = studentService;
    this.studentMapper = studentMapper;
  }

  /**
   * Lista los alumnos del grupo ordenados por nombre.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @return alumnos
   */
  @GetMapping("/api/v1/groups/{gid}/students")
  public List<StudentResponse> list(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid) {
    return studentMapper.toResponses(studentService.list(teacherId, gid));
  }

  /**
   * Inscribe un alumno en el grupo.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param request datos del alumno
   * @return 201 con {@code Location}
   */
  @PostMapping("/api/v1/groups/{gid}/students")
  public ResponseEntity<StudentResponse> add(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @Valid @RequestBody AddStudentRequest request) {
    Enrollment enrollment =
        studentService.add(teacherId, gid, request.matricula(), request.name(), request.email());
    return ResponseEntity.created(
            URI.create("/api/v1/groups/" + gid + "/students/" + enrollment.matricula()))
        .body(studentMapper.toResponse(enrollment));
  }

  /**
   * Da de baja al alumno del grupo.
   *
   * @param teacherId profesor autenticado
   * @param gid ULID del grupo
   * @param matricula matrícula del alumno
   * @return 204
   */
  @DeleteMapping("/api/v1/groups/{gid}/students/{matricula}")
  public ResponseEntity<Void> remove(
      @CurrentTeacher String teacherId,
      @PathVariable @Pattern(regexp = GroupController.ULID, message = ULID_MESSAGE) String gid,
      @PathVariable @Matricula String matricula) {
    studentService.remove(teacherId, gid, matricula);
    return ResponseEntity.noContent().build();
  }

  /**
   * Anonimiza al alumno si está inscrito en algún grupo del profesor.
   *
   * @param teacherId profesor autenticado
   * @param matricula matrícula del alumno
   * @return 204
   */
  @DeleteMapping("/api/v1/students/{matricula}")
  public ResponseEntity<Void> anonymize(
      @CurrentTeacher String teacherId, @PathVariable @Matricula String matricula) {
    studentService.anonymize(teacherId, matricula);
    return ResponseEntity.noContent().build();
  }
}
