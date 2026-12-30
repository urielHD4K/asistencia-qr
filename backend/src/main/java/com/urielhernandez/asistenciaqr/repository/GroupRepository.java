package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.repository.item.BaseItem;
import com.urielhernandez.asistenciaqr.repository.item.GroupItem;
import com.urielhernandez.asistenciaqr.repository.item.GroupNameLockItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.BatchWriteResult;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.WriteBatch;

/** Acceso a grupos (patrones AP1, AP2, AP3 y AP14 del diseño). */
@Repository
public class GroupRepository {

  static final String DUPLICATE_NAME = "Ya existe un grupo con ese nombre en el periodo";
  private static final int BATCH_SIZE = 25;
  private static final int MAX_BATCH_RETRIES = 5;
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
  public GroupRepository(TableProvider tables) {
    this.tables = tables;
  }

  /**
   * AP1: grupos de un profesor.
   *
   * @param teacherId {@code sub} del profesor
   * @return sus grupos
   */
  public List<Group> findByTeacher(String teacherId) {
    QueryConditional condition =
        QueryConditional.sortBeginsWith(
            Key.builder().partitionValue(Keys.teacher(teacherId)).sortValue(Keys.GROUP).build());
    return groups().query(condition).items().stream().map(GroupItem::toDomain).toList();
  }

  /**
   * AP2: grupo por id, solo si pertenece al profesor.
   *
   * @param teacherId {@code sub} del profesor
   * @param groupId id del grupo
   * @return el grupo o vacío si no existe o es ajeno
   */
  public Optional<Group> findById(String teacherId, String groupId) {
    GroupItem item = groups().getItem(groupKey(teacherId, groupId));
    return Optional.ofNullable(item).map(GroupItem::toDomain);
  }

  /**
   * AP3: crea el grupo y su candado de nombre en una transacción.
   *
   * @param group grupo nuevo
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si el nombre ya existe en
   *     el periodo
   */
  public void create(Group group) {
    TransactWriteItemsEnhancedRequest request =
        TransactWriteItemsEnhancedRequest.builder()
            .addPutItem(
                groups(), conditionalPut(GroupItem.class, GroupItem.from(group), NOT_EXISTS))
            .addPutItem(locks(), conditionalPut(GroupNameLockItem.class, lockOf(group), NOT_EXISTS))
            .build();
    DynamoDbErrors.run(() -> tables.client().transactWriteItems(request), DUPLICATE_NAME);
  }

  /**
   * Actualiza el grupo. Si cambian el nombre normalizado o el periodo, mueve el candado en la misma
   * transacción.
   *
   * @param previous estado actual guardado
   * @param updated estado nuevo con el mismo id y profesor
   * @throws com.urielhernandez.asistenciaqr.exception.ConflictException si el nombre nuevo ya
   *     existe o el grupo ya no existe
   */
  public void update(Group previous, Group updated) {
    GroupNameLockItem oldLock = lockOf(previous);
    GroupNameLockItem newLock = lockOf(updated);
    GroupItem item = GroupItem.from(updated);
    if (oldLock.getSk().equals(newLock.getSk())) {
      PutItemEnhancedRequest<GroupItem> put =
          PutItemEnhancedRequest.builder(GroupItem.class)
              .item(item)
              .conditionExpression(EXISTS)
              .build();
      DynamoDbErrors.run(() -> groups().putItem(put), DUPLICATE_NAME);
      return;
    }
    TransactWriteItemsEnhancedRequest request =
        TransactWriteItemsEnhancedRequest.builder()
            .addPutItem(groups(), conditionalPut(GroupItem.class, item, EXISTS))
            .addDeleteItem(
                locks(),
                Key.builder().partitionValue(oldLock.getPk()).sortValue(oldLock.getSk()).build())
            .addPutItem(locks(), conditionalPut(GroupNameLockItem.class, newLock, NOT_EXISTS))
            .build();
    DynamoDbErrors.run(() -> tables.client().transactWriteItems(request), DUPLICATE_NAME);
  }

  /**
   * AP14: borra el grupo, su candado, todos los ítems {@code PK=GROUP#gid} (inscripciones,
   * sesiones, candado de sesión abierta, cargas CSV) y, por cada sesión, los ítems {@code
   * PK=SESSION#sid} (registros de asistencia y candados de dispositivo). Los perfiles {@code
   * STUDENT#} se conservan porque pueden pertenecer a otros grupos.
   *
   * @param group grupo existente del profesor
   */
  public void delete(Group group) {
    List<Key> keys = new ArrayList<>();
    for (BaseItem item : queryPartition(Keys.group(group.id()))) {
      keys.add(keyOf(item));
      if (item.getSk().startsWith(Keys.SESSION)) {
        String sid = Keys.sidFromSessionSort(item.getSk());
        queryPartition(Keys.session(sid)).forEach(child -> keys.add(keyOf(child)));
      }
    }
    GroupNameLockItem lock = lockOf(group);
    keys.add(Key.builder().partitionValue(lock.getPk()).sortValue(lock.getSk()).build());
    keys.add(groupKey(group.teacherId(), group.id()));
    batchDelete(keys);
  }

  private List<BaseItem> queryPartition(String pk) {
    QueryConditional condition =
        QueryConditional.keyEqualTo(Key.builder().partitionValue(pk).build());
    return base().query(condition).items().stream().toList();
  }

  private void batchDelete(List<Key> keys) {
    DynamoDbTable<BaseItem> table = base();
    for (int from = 0; from < keys.size(); from += BATCH_SIZE) {
      List<Key> pending = keys.subList(from, Math.min(from + BATCH_SIZE, keys.size()));
      for (int attempt = 0; !pending.isEmpty(); attempt++) {
        if (attempt >= MAX_BATCH_RETRIES) {
          throw new IllegalStateException("No se pudieron borrar todos los ítems del grupo");
        }
        WriteBatch.Builder<BaseItem> batch =
            WriteBatch.builder(BaseItem.class).mappedTableResource(table);
        pending.forEach(batch::addDeleteItem);
        BatchWriteResult result =
            tables.client().batchWriteItem(r -> r.addWriteBatch(batch.build()));
        pending = result.unprocessedDeleteItemsForTable(table);
      }
    }
  }

  private static <T> TransactPutItemEnhancedRequest<T> conditionalPut(
      Class<T> type, T item, Expression condition) {
    return TransactPutItemEnhancedRequest.builder(type)
        .item(item)
        .conditionExpression(condition)
        .build();
  }

  private static GroupNameLockItem lockOf(Group group) {
    return GroupNameLockItem.from(group);
  }

  private static Key groupKey(String teacherId, String groupId) {
    return Key.builder()
        .partitionValue(Keys.teacher(teacherId))
        .sortValue(Keys.group(groupId))
        .build();
  }

  private static Key keyOf(BaseItem item) {
    return Key.builder().partitionValue(item.getPk()).sortValue(item.getSk()).build();
  }

  private DynamoDbTable<GroupItem> groups() {
    return tables.table(GroupItem.class);
  }

  private DynamoDbTable<GroupNameLockItem> locks() {
    return tables.table(GroupNameLockItem.class);
  }

  private DynamoDbTable<BaseItem> base() {
    return tables.table(BaseItem.class);
  }
}
