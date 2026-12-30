package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.repository.StudentRepository;
import com.urielhernandez.asistenciaqr.util.InputValidators;
import java.text.Collator;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Implementación de {@link StudentService}.
 *
 * <p>La anonimización reemplaza nombre y correo en el perfil y en todas las inscripciones. Los
 * registros de asistencia no necesitan cambios: según el modelo de datos solo guardan la matrícula,
 * el estado y las fechas, nunca nombre ni correo.
 */
@Service
public class StudentServiceImpl implements StudentService {
  /** Nombre que sustituye al real al anonimizar. */
  public static final String ANONYMIZED_NAME = "Alumno anonimizado";

  private static final String GROUP_NOT_FOUND = "El grupo no existe";
  private static final String STUDENT_NOT_FOUND = "El alumno no existe";

  private final GroupRepository groups;
  private final StudentRepository students;
  private final EnrollmentRepository enrollments;
  private final Clock clock;

  /**
   * Crea el servicio.
   *
   * @param groups repositorio de grupos
   * @param students repositorio de perfiles
   * @param enrollments repositorio de inscripciones
   * @param clock reloj para la fecha de inscripción
   */
  public StudentServiceImpl(
      GroupRepository groups,
      StudentRepository students,
      EnrollmentRepository enrollments,
      Clock clock) {
    this.groups = groups;
    this.students = students;
    this.enrollments = enrollments;
    this.clock = clock;
  }

  /**
   * Comparador por nombre en español con fuerza PRIMARY; desempata por matrícula.
   *
   * @return un comparador nuevo (Collator no es seguro entre hilos)
   */
  public static Comparator<Enrollment> byName() {
    Collator collator = Collator.getInstance(Locale.forLanguageTag("es-MX"));
    collator.setStrength(Collator.PRIMARY);
    return Comparator.comparing(Enrollment::name, collator).thenComparing(Enrollment::matricula);
  }

  @Override
  public Enrollment add(
      String teacherId, String groupId, String matricula, String name, String email) {
    requireGroup(teacherId, groupId);
    String id = InputValidators.normalizeMatricula(matricula);
    String cleanName = name.trim();
    String cleanEmail = email == null || email.isBlank() ? null : email.trim();
    Enrollment enrollment =
        new Enrollment(
            groupId, id, cleanName, cleanEmail, clock.instant().truncatedTo(ChronoUnit.SECONDS));
    enrollments.enroll(new Student(id, cleanName, cleanEmail, false), enrollment);
    return enrollment;
  }

  @Override
  public List<Enrollment> list(String teacherId, String groupId) {
    requireGroup(teacherId, groupId);
    return enrollments.findByGroup(groupId).stream().sorted(byName()).toList();
  }

  @Override
  public void remove(String teacherId, String groupId, String matricula) {
    requireGroup(teacherId, groupId);
    if (!enrollments.delete(groupId, normalizeOr404(matricula))) {
      throw new ResourceNotFoundException(STUDENT_NOT_FOUND);
    }
  }

  @Override
  public void anonymize(String teacherId, String matricula) {
    String id = normalizeOr404(matricula);
    boolean inOwnGroup =
        enrollments.findByStudent(id).stream()
            .anyMatch(e -> groups.findById(teacherId, e.groupId()).isPresent());
    if (!inOwnGroup) {
      throw new ResourceNotFoundException(STUDENT_NOT_FOUND);
    }
    students.anonymize(id, ANONYMIZED_NAME, null);
    enrollments.anonymize(id, ANONYMIZED_NAME, null);
  }

  private void requireGroup(String teacherId, String groupId) {
    if (groups.findById(teacherId, groupId).isEmpty()) {
      throw new ResourceNotFoundException(GROUP_NOT_FOUND);
    }
  }

  private static String normalizeOr404(String matricula) {
    if (!InputValidators.isValidMatricula(matricula)) {
      throw new ResourceNotFoundException(STUDENT_NOT_FOUND);
    }
    return InputValidators.normalizeMatricula(matricula);
  }
}
