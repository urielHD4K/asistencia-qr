package com.urielhernandez.asistenciaqr.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.Page;
import com.urielhernandez.asistenciaqr.domain.SessionStatus;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.InvalidCursorException;
import com.urielhernandez.asistenciaqr.repository.item.ClassSessionItem;
import com.urielhernandez.asistenciaqr.repository.item.OpenSessionLockItem;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

/** Acceso a sesiones de clase (patrones AP7 y AP8 del diseño). */
@Repository
public class ClassSessionRepository {

  static final String OPEN_SESSION_EXISTS = "El grupo ya tiene una sesión abierta";
  static final String ALREADY_CLOSED = "La sesión ya está cerrada";
  static final int PAGE_SIZE = 20;
  private static final String OPEN_CONDITION =
      "attribute_exists(PK) AND attribute_not_exists(closedAt)";
  private static final String PK = "PK";
  private static final String SK = "SK";
  private static final ObjectMapper JSON = new ObjectMapper();

  private final TableProvider tables;
  private final DynamoDbClient dynamo;
  private final Clock clock;

  /**
   * Crea el repositorio.
   *
   * @param tables proveedor de la tabla única
   * @param dynamo cliente de bajo nivel para expresiones de actualización
   * @param clock reloj para decidir qué sesiones están cerradas
   */
  public ClassSessionRepository(TableProvider tables, DynamoDbClient dynamo, Clock clock) {
    this.tables = tables;
    this.dynamo = dynamo;
    this.clock = clock;
  }

  /**
   * AP7: guarda la sesión y su candado de sesión abierta en una transacción. El candado se puede
   * reemplazar solo si no existe o si la sesión que lo tiene ya terminó.
   *
   * @param session sesión nueva; {@code startedAt} debe tener precisión de segundos
   * @throws ConflictException si el grupo ya tiene una sesión abierta
   */
  public void start(ClassSession session) {
    Expression lockCondition =
        Expression.builder()
            .expression("attribute_not_exists(PK) OR endsAt < :now")
            .putExpressionValue(":now", AttributeValue.fromN(epochNow()))
            .build();
    Expression notExists = Expression.builder().expression("attribute_not_exists(PK)").build();
    TransactWriteItemsEnhancedRequest request =
        TransactWriteItemsEnhancedRequest.builder()
            .addPutItem(
                locks(),
                TransactPutItemEnhancedRequest.builder(OpenSessionLockItem.class)
                    .item(OpenSessionLockItem.from(session))
                    .conditionExpression(lockCondition)
                    .build())
            .addPutItem(
                sessions(),
                TransactPutItemEnhancedRequest.builder(ClassSessionItem.class)
                    .item(ClassSessionItem.from(session))
                    .conditionExpression(notExists)
                    .build())
            .build();
    DynamoDbErrors.run(() -> tables.client().transactWriteItems(request), OPEN_SESSION_EXISTS);
  }

  /**
   * Lectura directa por clave completa (datos del Token_QR).
   *
   * @param groupId id del grupo
   * @param startedAt inicio de la sesión
   * @param sessionId id de la sesión
   * @return la sesión o vacío
   */
  public Optional<ClassSession> find(String groupId, Instant startedAt, String sessionId) {
    return Optional.ofNullable(sessions().getItem(sessionKey(groupId, startedAt, sessionId)))
        .map(ClassSessionItem::toDomain);
  }

  /**
   * Busca una sesión del grupo solo por su id.
   *
   * @param groupId id del grupo
   * @param sessionId id de la sesión
   * @return la sesión o vacío
   */
  public Optional<ClassSession> findById(String groupId, String sessionId) {
    QueryEnhancedRequest request =
        QueryEnhancedRequest.builder()
            .queryConditional(sessionPrefix(groupId))
            .filterExpression(
                Expression.builder()
                    .expression("sid = :sid")
                    .putExpressionValue(":sid", AttributeValue.fromS(sessionId))
                    .build())
            .build();
    return sessions().query(request).items().stream().findFirst().map(ClassSessionItem::toDomain);
  }

  /**
   * AP8: historial de sesiones del más reciente al más antiguo, de 20 en 20.
   *
   * @param groupId id del grupo
   * @param cursor cursor devuelto por la página anterior, o {@code null}
   * @return página con el cursor siguiente
   * @throws InvalidCursorException si el cursor es inválido
   */
  public Page<ClassSession> history(String groupId, String cursor) {
    QueryEnhancedRequest.Builder request =
        QueryEnhancedRequest.builder()
            .queryConditional(sessionPrefix(groupId))
            .scanIndexForward(false)
            .limit(PAGE_SIZE);
    if (cursor != null && !cursor.isBlank()) {
      request.exclusiveStartKey(decodeCursor(groupId, cursor));
    }
    var page = sessions().query(request.build()).iterator().next();
    List<ClassSession> items = page.items().stream().map(ClassSessionItem::toDomain).toList();
    Map<String, AttributeValue> last = page.lastEvaluatedKey();
    return new Page<>(items, last == null || last.isEmpty() ? null : encodeCursor(last));
  }

  /**
   * Cierra la sesión y libera el candado de sesión abierta si aún le pertenece.
   *
   * @param session sesión existente
   * @param closedAt instante de cierre
   * @return la sesión actualizada
   * @throws ConflictException si ya estaba cerrada manualmente o no existe
   */
  public ClassSession close(ClassSession session, Instant closedAt) {
    UpdateItemResponse response;
    try {
      response =
          dynamo.updateItem(
              r ->
                  r.tableName(tableName())
                      .key(rawSessionKey(session.groupId(), session.startedAt(), session.id()))
                      .updateExpression("SET closedAt = :closedAt")
                      .conditionExpression(OPEN_CONDITION)
                      .expressionAttributeValues(
                          Map.of(":closedAt", AttributeValue.fromS(closedAt.toString())))
                      .returnValues(ReturnValue.ALL_NEW));
    } catch (ConditionalCheckFailedException e) {
      throw new ConflictException(ALREADY_CLOSED);
    }
    try {
      dynamo.deleteItem(
          r ->
              r.tableName(tableName())
                  .key(
                      Map.of(
                          PK, AttributeValue.fromS(Keys.group(session.groupId())),
                          SK, AttributeValue.fromS(Keys.OPEN_SESSION)))
                  .conditionExpression("sid = :sid")
                  .expressionAttributeValues(Map.of(":sid", AttributeValue.fromS(session.id()))));
    } catch (ConditionalCheckFailedException e) {
      // El candado ya no existe o pertenece a otra sesión: no hay nada que liberar.
    }
    return sessions().tableSchema().mapToItem(response.attributes()).toDomain();
  }

  /**
   * Suma un intento bloqueado a la sesión de forma atómica.
   *
   * @param groupId id del grupo
   * @param startedAt inicio de la sesión
   * @param sessionId id de la sesión
   * @return el nuevo total de intentos bloqueados
   */
  public int incrementBlockedAttempts(String groupId, Instant startedAt, String sessionId) {
    UpdateItemResponse response =
        DynamoDbErrors.translate(
            () ->
                dynamo.updateItem(
                    r ->
                        r.tableName(tableName())
                            .key(rawSessionKey(groupId, startedAt, sessionId))
                            .updateExpression("ADD blockedAttempts :one")
                            .conditionExpression("attribute_exists(PK)")
                            .expressionAttributeValues(Map.of(":one", AttributeValue.fromN("1")))
                            .returnValues(ReturnValue.UPDATED_NEW)),
            "La sesión no existe");
    return Integer.parseInt(response.attributes().get("blockedAttempts").n());
  }

  /**
   * Sesiones cerradas del grupo cuyo inicio está en [from, to].
   *
   * @param groupId id del grupo
   * @param from inicio del rango, inclusivo
   * @param to fin del rango, inclusivo
   * @return sesiones cerradas en orden cronológico
   */
  public List<ClassSession> findClosedInRange(String groupId, Instant from, Instant to) {
    Instant now = clock.instant();
    QueryConditional range =
        QueryConditional.sortBetween(
            Key.builder()
                .partitionValue(Keys.group(groupId))
                .sortValue(Keys.SESSION + from.toString())
                .build(),
            Key.builder()
                .partitionValue(Keys.group(groupId))
                .sortValue(Keys.sessionSort(to.toString(), "~"))
                .build());
    return sessions().query(range).items().stream()
        .map(ClassSessionItem::toDomain)
        .filter(s -> !s.startedAt().isBefore(from) && !s.startedAt().isAfter(to))
        .filter(s -> s.effectiveStatus(now) == SessionStatus.CLOSED)
        .toList();
  }

  private String epochNow() {
    return Long.toString(clock.instant().getEpochSecond());
  }

  private static String encodeCursor(Map<String, AttributeValue> key) {
    Map<String, String> plain = new LinkedHashMap<>();
    plain.put(PK, key.get(PK).s());
    plain.put(SK, key.get(SK).s());
    try {
      byte[] json = JSON.writeValueAsBytes(plain);
      return Base64.getUrlEncoder().withoutPadding().encodeToString(json);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("No se pudo serializar el cursor", e);
    }
  }

  private static Map<String, AttributeValue> decodeCursor(String groupId, String cursor) {
    Map<String, String> plain;
    try {
      byte[] json = Base64.getUrlDecoder().decode(cursor);
      plain = JSON.readValue(new String(json, StandardCharsets.UTF_8), new TypeReference<>() {});
    } catch (IllegalArgumentException | JsonProcessingException e) {
      throw new InvalidCursorException();
    }
    if (plain == null || plain.size() != 2) {
      throw new InvalidCursorException();
    }
    String pk = plain.get(PK);
    String sk = plain.get(SK);
    if (!Keys.group(groupId).equals(pk) || sk == null || !sk.startsWith(Keys.SESSION)) {
      throw new InvalidCursorException();
    }
    return Map.of(PK, AttributeValue.fromS(pk), SK, AttributeValue.fromS(sk));
  }

  private static QueryConditional sessionPrefix(String groupId) {
    return QueryConditional.sortBeginsWith(
        Key.builder().partitionValue(Keys.group(groupId)).sortValue(Keys.SESSION).build());
  }

  private static Key sessionKey(String groupId, Instant startedAt, String sessionId) {
    return Key.builder()
        .partitionValue(Keys.group(groupId))
        .sortValue(Keys.sessionSort(startedAt.toString(), sessionId))
        .build();
  }

  private static Map<String, AttributeValue> rawSessionKey(
      String groupId, Instant startedAt, String sessionId) {
    return Map.of(
        PK, AttributeValue.fromS(Keys.group(groupId)),
        SK, AttributeValue.fromS(Keys.sessionSort(startedAt.toString(), sessionId)));
  }

  private String tableName() {
    return sessions().tableName();
  }

  private DynamoDbTable<ClassSessionItem> sessions() {
    return tables.table(ClassSessionItem.class);
  }

  private DynamoDbTable<OpenSessionLockItem> locks() {
    return tables.table(OpenSessionLockItem.class);
  }
}
