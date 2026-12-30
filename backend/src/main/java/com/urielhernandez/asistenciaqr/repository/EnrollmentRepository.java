package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.repository.item.BaseItem;
import com.urielhernandez.asistenciaqr.repository.item.EnrollmentItem;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbIndex;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.BatchWriteResult;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.WriteBatch;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/** Acceso a inscripciones (patrones AP4, AP5, AP6 y AP12 del diseño). */
@Repository
public class EnrollmentRepository {

  static final String ALREADY_ENROLLED = "El alumno ya está inscrito en el grupo";
  private static final int BATCH_SIZE = 25;
  private static final int MAX_BATCH_RETRIES = 5;
  private static final Expression NOT_EXISTS =
      Expression.builder().expression("attribute_not_exists(PK)").build();
  private static final Expression EXISTS =
      Expression.builder().expression("attribute_exists(PK)").build();

  private final TableProvider tables;
  private final StudentRepository students;

  /**
   * Crea el repositorio.
   *
   * @param tables proveedor de la tabla única
   * @param students repositorio de perfiles
   */
  public EnrollmentRepository(TableProvider tables, StudentRepository students) {
    this.tables = tables;
    this.students = students;
  }

  /**
   * AP4: inscripciones de un grupo, en el orden de la SK (matrícula).
   *
   * @param groupId id del grupo
   * @return sus inscripciones
   */
  public List<Enrollment> findByGroup(String groupId) {
    QueryConditional condition =
        QueryConditional.sortBeginsWith(
            Key.builder().partitionValue(Keys.group(groupId)).sortValue(Keys.STUDENT).build());
    return enrollments().query(condition).items().stream().map(EnrollmentItem::toDomain).toList();
  }

  /**
   * Inscripción de un alumno en un grupo.
   *
   * @param groupId id del grupo
   * @param matricula matrícula
   * @return la inscripción o vacío
   */
  public Optional<Enrollment> find(String groupId, String matricula) {
    return Optional.ofNullable(enrollments().getItem(key(groupId, matricula)))
        .map(EnrollmentItem::toDomain);
  }

  /**
   * AP5: crea el perfil si no existe y luego la inscripción con {@code attribute_not_exists}. El
   * perfil se escribe aparte porque, dentro de una transacción, su condición fallida cancelaría la
   * inscripción; un perfil sin inscripción es inofensivo.
   *
   * @param student perfil del alumno
   * @param enrollment inscripción nueva
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si ya está inscrito
   */
  public void enroll(Student student, Enrollment enrollment) {
    students.createIfAbsent(student);
    PutItemEnhancedRequest<EnrollmentItem> put =
        PutItemEnhancedRequest.builder(EnrollmentItem.class)
            .item(EnrollmentItem.from(enrollment))
            .conditionExpression(NOT_EXISTS)
            .build();
    DynamoDbErrors.run(() -> enrollments().putItem(put), ALREADY_ENROLLED);
  }

  /**
   * AP6: inscripción masiva. El llamador ya filtró duplicados; las inscripciones se escriben en
   * lotes de 25 reintentando los ítems no procesados.
   *
   * @param newStudents perfiles a crear si no existen
   * @param newEnrollments inscripciones nuevas
   */
  public void enrollAll(List<Student> newStudents, List<Enrollment> newEnrollments) {
    newStudents.forEach(students::createIfAbsent);
    DynamoDbTable<EnrollmentItem> table = enrollments();
    List<EnrollmentItem> items = newEnrollments.stream().map(EnrollmentItem::from).toList();
    for (int from = 0; from < items.size(); from += BATCH_SIZE) {
      List<EnrollmentItem> pending = items.subList(from, Math.min(from + BATCH_SIZE, items.size()));
      for (int attempt = 0; !pending.isEmpty(); attempt++) {
        if (attempt >= MAX_BATCH_RETRIES) {
          throw new IllegalStateException("No se pudieron guardar todas las inscripciones");
        }
        WriteBatch.Builder<EnrollmentItem> batch =
            WriteBatch.builder(EnrollmentItem.class).mappedTableResource(table);
        pending.forEach(batch::addPutItem);
        BatchWriteResult result =
            tables.client().batchWriteItem(r -> r.addWriteBatch(batch.build()));
        pending = result.unprocessedPutItemsForTable(table);
      }
    }
  }

  /**
   * AP12: inscripciones de un alumno en todos los grupos (vía GSI1).
   *
   * @param matricula matrícula
   * @return sus inscripciones
   */
  public List<Enrollment> findByStudent(String matricula) {
    DynamoDbIndex<EnrollmentItem> index = enrollments().index(BaseItem.GSI1);
    QueryConditional condition =
        QueryConditional.sortBeginsWith(
            Key.builder().partitionValue(Keys.student(matricula)).sortValue(Keys.GROUP).build());
    return index.query(condition).stream()
        .flatMap(page -> page.items().stream())
        .map(EnrollmentItem::toDomain)
        .toList();
  }

  /**
   * Da de baja al alumno del grupo.
   *
   * @param groupId id del grupo
   * @param matricula matrícula
   * @return {@code true} si existía la inscripción
   */
  public boolean delete(String groupId, String matricula) {
    return enrollments().deleteItem(key(groupId, matricula)) != null;
  }

  /**
   * Sustituye nombre y correo en todas las inscripciones del alumno.
   *
   * @param matricula matrícula
   * @param name nombre sustituto
   * @param email correo sustituto, puede ser nulo
   */
  public void anonymize(String matricula, String name, String email) {
    for (Enrollment e : findByStudent(matricula)) {
      Enrollment masked = new Enrollment(e.groupId(), matricula, name, email, e.enrolledAt());
      PutItemEnhancedRequest<EnrollmentItem> put =
          PutItemEnhancedRequest.builder(EnrollmentItem.class)
              .item(EnrollmentItem.from(masked))
              .conditionExpression(EXISTS)
              .build();
      try {
        enrollments().putItem(put);
      } catch (ConditionalCheckFailedException ignored) {
        // La inscripción se borró entre la consulta y la escritura; no hay nada que anonimizar.
      }
    }
  }

  private static Key key(String groupId, String matricula) {
    return Key.builder()
        .partitionValue(Keys.group(groupId))
        .sortValue(Keys.student(matricula))
        .build();
  }

  private DynamoDbTable<EnrollmentItem> enrollments() {
    return tables.table(EnrollmentItem.class);
  }
}
