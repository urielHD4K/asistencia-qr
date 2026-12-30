package com.urielhernandez.asistenciaqr.support;

import com.urielhernandez.asistenciaqr.repository.FileStorageRepository;
import java.net.URI;
import java.util.UUID;
import org.testcontainers.containers.GenericContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Soporte de pruebas de integración con Adobe S3Mock. Un contenedor singleton se inicia la primera
 * vez que se usa la clase; {@link #newBucket()} crea un bucket aislado por prueba.
 */
public final class S3IntegrationSupport {

  /** Contenedor compartido; lo detiene Ryuk al terminar la JVM. */
  @SuppressWarnings("resource")
  public static final GenericContainer<?> S3MOCK =
      new GenericContainer<>("adobe/s3mock:3.11.0").withExposedPorts(9090);

  /** Cliente S3 con estilo de ruta apuntando al contenedor. */
  public static final S3Client S3;

  /** Firmador de URLs apuntando al contenedor. */
  public static final S3Presigner PRESIGNER;

  static {
    S3MOCK.start();
    URI endpoint = URI.create("http://" + S3MOCK.getHost() + ":" + S3MOCK.getMappedPort(9090));
    StaticCredentialsProvider creds =
        StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local"));
    S3Configuration pathStyle = S3Configuration.builder().pathStyleAccessEnabled(true).build();
    S3 =
        S3Client.builder()
            .endpointOverride(endpoint)
            .region(Region.US_EAST_1)
            .credentialsProvider(creds)
            .serviceConfiguration(pathStyle)
            .httpClient(UrlConnectionHttpClient.create())
            .build();
    PRESIGNER =
        S3Presigner.builder()
            .endpointOverride(endpoint)
            .region(Region.US_EAST_1)
            .credentialsProvider(creds)
            .serviceConfiguration(pathStyle)
            .build();
  }

  private S3IntegrationSupport() {}

  /**
   * Crea un bucket con nombre aleatorio.
   *
   * @return nombre del bucket
   */
  public static String newBucket() {
    String bucket = "it-" + UUID.randomUUID();
    S3.createBucket(r -> r.bucket(bucket));
    return bucket;
  }

  /**
   * Repositorio de archivos sobre un bucket.
   *
   * @param bucket nombre del bucket
   * @return repositorio nuevo
   */
  public static FileStorageRepository fileStorage(String bucket) {
    return new FileStorageRepository(S3, PRESIGNER, bucket);
  }
}
