package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.domain.CsvUpload;
import com.urielhernandez.asistenciaqr.repository.item.CsvUploadItem;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;

/** Acceso a los ítems {@code CsvUpload}. */
@Repository
public class CsvUploadRepository {

  private final TableProvider tables;

  /**
   * Crea el repositorio.
   *
   * @param tables proveedor de la tabla única
   */
  public CsvUploadRepository(TableProvider tables) {
    this.tables = tables;
  }

  /**
   * Guarda la carga.
   *
   * @param upload carga nueva
   */
  public void save(CsvUpload upload) {
    table().putItem(CsvUploadItem.from(upload));
  }

  /**
   * Busca una carga dentro de un grupo.
   *
   * @param groupId id del grupo
   * @param uploadId id de la carga
   * @return la carga o vacío
   */
  public Optional<CsvUpload> find(String groupId, String uploadId) {
    return Optional.ofNullable(table().getItem(key(groupId, uploadId)))
        .map(CsvUploadItem::toDomain);
  }

  /**
   * Borra la carga.
   *
   * @param groupId id del grupo
   * @param uploadId id de la carga
   */
  public void delete(String groupId, String uploadId) {
    table().deleteItem(key(groupId, uploadId));
  }

  private static Key key(String groupId, String uploadId) {
    return Key.builder()
        .partitionValue(Keys.group(groupId))
        .sortValue(Keys.upload(uploadId))
        .build();
  }

  private DynamoDbTable<CsvUploadItem> table() {
    return tables.table(CsvUploadItem.class);
  }
}
