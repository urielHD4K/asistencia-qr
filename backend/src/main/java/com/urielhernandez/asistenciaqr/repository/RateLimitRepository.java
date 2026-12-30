package com.urielhernandez.asistenciaqr.repository;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

/** Contadores por IP y minuto para el límite de intentos (AP13). */
@Repository
public class RateLimitRepository {
  static final long TTL_SECONDS = 120;

  private final DynamoDbClient client;
  private final String tableName;

  /**
   * Crea el repositorio. Usa el cliente de bajo nivel porque el cliente mejorado no expone {@code
   * ADD}.
   *
   * @param client cliente de DynamoDB
   * @param tableName nombre de la tabla única
   */
  public RateLimitRepository(
      DynamoDbClient client, @Value("${app.aws.dynamodb.table}") String tableName) {
    this.client = client;
    this.tableName = tableName;
  }

  /**
   * Incrementa en uno el contador de la IP en el minuto indicado.
   *
   * @param ipHash SHA-256 en hexadecimal de la IP
   * @param epochMinute minuto desde la época Unix
   * @return el conteo tras el incremento
   */
  public long increment(String ipHash, long epochMinute) {
    UpdateItemResponse response =
        client.updateItem(
            r ->
                r.tableName(tableName)
                    .key(
                        Map.of(
                            "PK", AttributeValue.fromS(Keys.rate(ipHash)),
                            "SK", AttributeValue.fromS(Long.toString(epochMinute))))
                    .updateExpression("ADD #count :one SET expiresAt = :exp")
                    .expressionAttributeNames(Map.of("#count", "count"))
                    .expressionAttributeValues(
                        Map.of(
                            ":one", AttributeValue.fromN("1"),
                            ":exp",
                                AttributeValue.fromN(
                                    Long.toString(epochMinute * 60 + TTL_SECONDS))))
                    .returnValues(ReturnValue.UPDATED_NEW));
    return Long.parseLong(response.attributes().get("count").n());
  }
}
