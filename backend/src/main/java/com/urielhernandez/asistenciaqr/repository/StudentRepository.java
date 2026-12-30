package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.repository.item.StudentItem;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/** Acceso a perfiles globales de alumnos ({@code STUDENT#matricula / PROFILE}). */
@Repository
public class StudentRepository {

  static final String NOT_FOUND = "El alumno no existe";
  private static final Expression NOT_EXISTS =
      Expression.builder().expression("attribute_not_exists(PK)").build();
  private static final Expression EXISTS =
      Expression.builder().expression("attribute_exists(PK)").build();

  private final TableProvider tables;

  /**
   * Crea el repositorio.
   *
   * @param tables proveedor de la tabla única
   */
  public StudentRepository(TableProvider tables) {
    this.tables = tables;
  }

  /**
   * Perfil de un alumno.
   *
   * @param matricula matrícula normalizada
   * @return el perfil o vacío
   */
  public Optional<Student> findById(String matricula) {
    return Optional.ofNullable(students().getItem(key(matricula))).map(StudentItem::toDomain);
  }

  /**
   * Crea el perfil solo si no existe; un perfil existente no se modifica ni provoca error.
   *
   * @param student perfil nuevo
   * @return {@code true} si se creó, {@code false} si ya existía
   */
  public boolean createIfAbsent(Student student) {
    PutItemEnhancedRequest<StudentItem> put =
        PutItemEnhancedRequest.builder(StudentItem.class)
            .item(StudentItem.from(student))
            .conditionExpression(NOT_EXISTS)
            .build();
    try {
      students().putItem(put);
      return true;
    } catch (ConditionalCheckFailedException e) {
      return false;
    }
  }

  /**
   * Reemplaza nombre y correo del perfil y lo marca como anonimizado.
   *
   * @param matricula matrícula del alumno
   * @param name nombre sustituto
   * @param email correo sustituto, puede ser nulo
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si el perfil no existe
   */
  public void anonymize(String matricula, String name, String email) {
    PutItemEnhancedRequest<StudentItem> put =
        PutItemEnhancedRequest.builder(StudentItem.class)
            .item(StudentItem.from(new Student(matricula, name, email, true)))
            .conditionExpression(EXISTS)
            .build();
    DynamoDbErrors.run(() -> students().putItem(put), NOT_FOUND);
  }

  private static Key key(String matricula) {
    return Key.builder().partitionValue(Keys.student(matricula)).sortValue(Keys.PROFILE).build();
  }

  private DynamoDbTable<StudentItem> students() {
    return tables.table(StudentItem.class);
  }
}
