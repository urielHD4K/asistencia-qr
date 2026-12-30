package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.repository.item.AttendanceItem;
import com.urielhernandez.asistenciaqr.repository.item.BaseItem;
import com.urielhernandez.asistenciaqr.repository.item.DeviceLockItem;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Select;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/** Acceso a registros de asistencia y candados de dispositivo (AP9 a AP12 del diseño). */
@Repository
public class AttendanceRepository {

  static final String ALREADY_REGISTERED = "El alumno ya registró asistencia en esta sesión";
  private static final Expression NOT_EXISTS =
      Expression.builder().expression("attribute_not_exists(PK)").build();
  private static final String RANGE_END = "~";

  private final TableProvider tables;
  private final DynamoDbClient client;

  /**
   * Crea el repositorio.
   *
   * @param tables proveedor de la tabla única
   * @param client cliente de bajo nivel, usado para consultas {@code Select=COUNT}
   */
  public AttendanceRepository(TableProvider tables, DynamoDbClient client) {
    this.tables = tables;
    this.client = client;
  }

  /**
   * AP9: guarda el registro y el candado del dispositivo en una transacción, ambos con {@code
   * attribute_not_exists(PK)}.
   *
   * @param attendance registro nuevo
   * @param deviceId identificador del dispositivo
   * @param sessionEndsAt fin de la sesión, base del TTL del candado
   * @throws ConflictException si la matrícula ya tiene registro o el dispositivo ya registró a la
   *     misma matrícula
   * @throws DeviceAlreadyUsedException si el dispositivo ya registró otra matrícula
   */
  public void register(AttendanceRecord attendance, UUID deviceId, Instant sessionEndsAt) {
    AttendanceItem item = AttendanceItem.from(attendance);
    DeviceLockItem lock =
        DeviceLockItem.of(attendance.sessionId(), deviceId, attendance.matricula(), sessionEndsAt);
    try {
      tables
          .client()
          .transactWriteItems(
              r ->
                  r.addPutItem(
                          records(),
                          TransactPutItemEnhancedRequest.builder(AttendanceItem.class)
                              .item(item)
                              .conditionExpression(NOT_EXISTS)
                              .build())
                      .addPutItem(
                          locks(),
                          TransactPutItemEnhancedRequest.builder(DeviceLockItem.class)
                              .item(lock)
                              .conditionExpression(NOT_EXISTS)
                              .build()));
    } catch (TransactionCanceledException e) {
      if (!DynamoDbErrors.isConditionFailure(e)) {
        throw e;
      }
      throw resolveConflict(attendance, lock);
    }
  }

  private RuntimeException resolveConflict(AttendanceRecord attendance, DeviceLockItem lock) {
    if (find(attendance.sessionId(), attendance.matricula()).isPresent()) {
      return new ConflictException(ALREADY_REGISTERED);
    }
    DeviceLockItem existing =
        locks().getItem(Key.builder().partitionValue(lock.getPk()).sortValue(lock.getSk()).build());
    if (existing != null && !attendance.matricula().equals(existing.getMatricula())) {
      return new DeviceAlreadyUsedException();
    }
    return new ConflictException(ALREADY_REGISTERED);
  }

  /**
   * Registro de un alumno en una sesión.
   *
   * @param sessionId id de la sesión
   * @param matricula matrícula
   * @return el registro o vacío
   */
  public Optional<AttendanceRecord> find(String sessionId, String matricula) {
    return Optional.ofNullable(records().getItem(key(sessionId, matricula)))
        .map(AttendanceItem::toDomain);
  }

  /**
   * AP10: registros de una sesión.
   *
   * @param sessionId id de la sesión
   * @return sus registros, en orden de matrícula
   */
  public List<AttendanceRecord> findBySession(String sessionId) {
    QueryConditional condition =
        QueryConditional.sortBeginsWith(
            Key.builder().partitionValue(Keys.session(sessionId)).sortValue(Keys.STUDENT).build());
    return records().query(condition).items().stream().map(AttendanceItem::toDomain).toList();
  }

  /**
   * AP10: número de registros de una sesión con {@code Select=COUNT}.
   *
   * @param sessionId id de la sesión
   * @return número de registros
   */
  public int countBySession(String sessionId) {
    Map<String, AttributeValue> values =
        Map.of(
            ":pk", AttributeValue.fromS(Keys.session(sessionId)),
            ":sk", AttributeValue.fromS(Keys.STUDENT));
    return client
        .queryPaginator(
            r ->
                r.tableName(records().tableName())
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :sk)")
                    .expressionAttributeValues(values)
                    .select(Select.COUNT))
        .stream()
        .mapToInt(page -> page.count())
        .sum();
  }

  /**
   * AP11: registros de un grupo en sesiones iniciadas en [from, to] (vía GSI2).
   *
   * @param groupId id del grupo
   * @param from inicio del rango, inclusivo
   * @param to fin del rango, inclusivo
   * @return registros ordenados por inicio de sesión
   */
  public List<AttendanceRecord> findByGroupInRange(String groupId, Instant from, Instant to) {
    String pk = Keys.group(groupId);
    QueryConditional condition =
        QueryConditional.sortBetween(
            Key.builder().partitionValue(pk).sortValue(from.toString()).build(),
            Key.builder().partitionValue(pk).sortValue(to.toString() + RANGE_END).build());
    return records().index(BaseItem.GSI2).query(condition).stream()
        .flatMap(page -> page.items().stream())
        .map(AttendanceItem::toDomain)
        .toList();
  }

  /**
   * AP12: registros de un alumno en todas las sesiones (vía GSI1).
   *
   * @param matricula matrícula
   * @return sus registros
   */
  public List<AttendanceRecord> findByStudent(String matricula) {
    QueryConditional condition =
        QueryConditional.sortBeginsWith(
            Key.builder()
                .partitionValue(Keys.student(matricula))
                .sortValue(Keys.ATTENDANCE)
                .build());
    return records().index(BaseItem.GSI1).query(condition).stream()
        .flatMap(page -> page.items().stream())
        .map(AttendanceItem::toDomain)
        .toList();
  }

  /**
   * Corrección manual: crea o sustituye el registro con {@code manual=true}. Conserva {@code
   * recordedAt} si el registro existía; si no, usa {@code now}.
   *
   * @param sessionId id de la sesión
   * @param groupId id del grupo
   * @param sessionStartedAt inicio de la sesión
   * @param matricula matrícula
   * @param status estado nuevo
   * @param now instante de la corrección
   * @return el registro guardado
   */
  public AttendanceRecord updateStatus(
      String sessionId,
      String groupId,
      Instant sessionStartedAt,
      String matricula,
      AttendanceStatus status,
      Instant now) {
    Instant recordedAt = find(sessionId, matricula).map(AttendanceRecord::recordedAt).orElse(now);
    AttendanceRecord updated =
        new AttendanceRecord(
            sessionId, groupId, matricula, sessionStartedAt, status, recordedAt, true, now);
    records().putItem(AttendanceItem.from(updated));
    return updated;
  }

  private static Key key(String sessionId, String matricula) {
    return Key.builder()
        .partitionValue(Keys.session(sessionId))
        .sortValue(Keys.student(matricula))
        .build();
  }

  private DynamoDbTable<AttendanceItem> records() {
    return tables.table(AttendanceItem.class);
  }

  private DynamoDbTable<DeviceLockItem> locks() {
    return tables.table(DeviceLockItem.class);
  }
}
