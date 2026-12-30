package com.urielhernandez.asistenciaqr.support;

import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.repository.StudentRepository;
import com.urielhernandez.asistenciaqr.repository.TableProvider;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.containers.GenericContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

/**
 * Base de pruebas de integración con DynamoDB Local. Un contenedor singleton se comparte entre
 * todas las clases; cada prueba recibe una tabla nueva con nombre aleatorio (mismo esquema que
 * {@code scripts/local/create-table.json}), por lo que no hay que limpiar datos entre pruebas.
 */
public abstract class DynamoDbIntegrationTest {

  /** Contenedor compartido; lo detiene Ryuk al terminar la JVM. */
  @SuppressWarnings("resource")
  protected static final GenericContainer<?> DYNAMODB =
      new GenericContainer<>("amazon/dynamodb-local:2.5.2")
          .withCommand("-jar DynamoDBLocal.jar -inMemory -sharedDb")
          .withExposedPorts(8000);

  /** Cliente de bajo nivel apuntando al contenedor. */
  protected static final DynamoDbClient DYNAMO_CLIENT;

  /** Cliente mejorado apuntando al contenedor. */
  protected static final DynamoDbEnhancedClient ENHANCED_CLIENT;

  static {
    DYNAMODB.start();
    DYNAMO_CLIENT =
        DynamoDbClient.builder()
            .endpointOverride(
                URI.create("http://" + DYNAMODB.getHost() + ":" + DYNAMODB.getMappedPort(8000)))
            .region(Region.US_EAST_1)
            .credentialsProvider(
                StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")))
            .httpClient(UrlConnectionHttpClient.create())
            .build();
    ENHANCED_CLIENT = DynamoDbEnhancedClient.builder().dynamoDbClient(DYNAMO_CLIENT).build();
  }

  /** Nombre de la tabla de la prueba actual. */
  protected String tableName;

  /** Proveedor de tabla para construir repositorios. */
  protected TableProvider tables;

  /** Crea una tabla nueva y su {@link TableProvider}. */
  @BeforeEach
  void createTable() {
    tableName = "it-" + UUID.randomUUID();
    DYNAMO_CLIENT.createTable(
        r ->
            r.tableName(tableName)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(
                    attr("PK"),
                    attr("SK"),
                    attr("GSI1PK"),
                    attr("GSI1SK"),
                    attr("GSI2PK"),
                    attr("GSI2SK"))
                .keySchema(key("PK", KeyType.HASH), key("SK", KeyType.RANGE))
                .globalSecondaryIndexes(gsi("GSI1"), gsi("GSI2")));
    DYNAMO_CLIENT.updateTimeToLive(
        r ->
            r.tableName(tableName)
                .timeToLiveSpecification(t -> t.attributeName("expiresAt").enabled(true)));
    tables = new TableProvider(ENHANCED_CLIENT, tableName);
  }

  /**
   * Repositorio de grupos sobre la tabla de la prueba.
   *
   * @return repositorio nuevo
   */
  protected GroupRepository groupRepository() {
    return new GroupRepository(tables);
  }

  /**
   * Repositorio de alumnos sobre la tabla de la prueba.
   *
   * @return repositorio nuevo
   */
  protected StudentRepository studentRepository() {
    return new StudentRepository(tables);
  }

  /**
   * Repositorio de inscripciones sobre la tabla de la prueba.
   *
   * @return repositorio nuevo
   */
  protected EnrollmentRepository enrollmentRepository() {
    return new EnrollmentRepository(tables, studentRepository());
  }

  /**
   * Repositorio de límites por IP sobre la tabla de la prueba.
   *
   * @return repositorio nuevo
   */
  protected com.urielhernandez.asistenciaqr.repository.RateLimitRepository rateLimitRepository() {
    return new com.urielhernandez.asistenciaqr.repository.RateLimitRepository(
        DYNAMO_CLIENT, tableName);
  }

  /**
   * Repositorio de asistencia sobre la tabla de la prueba.
   *
   * @return repositorio nuevo
   */
  protected AttendanceRepository attendanceRepository() {
    return new AttendanceRepository(tables, DYNAMO_CLIENT);
  }

  /**
   * Repositorio de sesiones sobre la tabla de la prueba.
   *
   * @param clock reloj que decide qué sesiones están cerradas
   * @return repositorio nuevo
   */
  protected com.urielhernandez.asistenciaqr.repository.ClassSessionRepository
      classSessionRepository(java.time.Clock clock) {
    return new com.urielhernandez.asistenciaqr.repository.ClassSessionRepository(
        tables, DYNAMO_CLIENT, clock);
  }

  /**
   * Escribe un ítem crudo con PK, SK y atributos de texto adicionales.
   *
   * @param pk clave de partición
   * @param sk clave de ordenamiento
   * @param attrs pares nombre, valor adicionales
   */
  protected void putRaw(String pk, String sk, String... attrs) {
    Map<String, AttributeValue> item = new HashMap<>();
    item.put("PK", AttributeValue.fromS(pk));
    item.put("SK", AttributeValue.fromS(sk));
    for (int i = 0; i + 1 < attrs.length; i += 2) {
      item.put(attrs[i], AttributeValue.fromS(attrs[i + 1]));
    }
    DYNAMO_CLIENT.putItem(r -> r.tableName(tableName).item(item));
  }

  /**
   * Lee todos los ítems de la tabla con un Scan.
   *
   * @return ítems crudos
   */
  protected List<Map<String, AttributeValue>> scanAll() {
    return DYNAMO_CLIENT.scanPaginator(r -> r.tableName(tableName)).items().stream().toList();
  }

  private static AttributeDefinition attr(String name) {
    return AttributeDefinition.builder()
        .attributeName(name)
        .attributeType(ScalarAttributeType.S)
        .build();
  }

  private static KeySchemaElement key(String name, KeyType type) {
    return KeySchemaElement.builder().attributeName(name).keyType(type).build();
  }

  private static GlobalSecondaryIndex gsi(String name) {
    return GlobalSecondaryIndex.builder()
        .indexName(name)
        .keySchema(key(name + "PK", KeyType.HASH), key(name + "SK", KeyType.RANGE))
        .projection(p -> p.projectionType(ProjectionType.ALL))
        .build();
  }
}
