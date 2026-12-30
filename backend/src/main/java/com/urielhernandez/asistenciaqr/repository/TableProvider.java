package com.urielhernandez.asistenciaqr.repository;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

/** Entrega vistas tipadas de la tabla única cuyo nombre viene de {@code app.aws.dynamodb.table}. */
@Component
public class TableProvider {

  private final DynamoDbEnhancedClient client;
  private final String tableName;
  private final Map<Class<?>, DynamoDbTable<?>> tables = new ConcurrentHashMap<>();

  /**
   * Crea el proveedor.
   *
   * @param client cliente mejorado
   * @param tableName nombre de la tabla
   */
  public TableProvider(
      DynamoDbEnhancedClient client, @Value("${app.aws.dynamodb.table}") String tableName) {
    this.client = client;
    this.tableName = tableName;
  }

  /**
   * Devuelve la tabla mapeada al bean indicado.
   *
   * @param beanClass clase anotada con {@code @DynamoDbBean}
   * @param <T> tipo del ítem
   * @return la tabla tipada
   */
  @SuppressWarnings("unchecked")
  public <T> DynamoDbTable<T> table(Class<T> beanClass) {
    return (DynamoDbTable<T>)
        tables.computeIfAbsent(
            beanClass, c -> client.table(tableName, TableSchema.fromBean(beanClass)));
  }

  /**
   * Cliente mejorado para transacciones y escrituras por lotes.
   *
   * @return el cliente
   */
  public DynamoDbEnhancedClient client() {
    return client;
  }
}
