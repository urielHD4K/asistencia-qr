package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import java.io.InputStream;
import java.net.URL;
import java.time.Duration;
import java.util.OptionalLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Acceso al bucket privado de archivos ({@code csv/} y {@code reports/}).
 *
 * <p>Una URL PUT prefirmada no puede limitar el tamaño del cuerpo: solo fija método, clave y {@code
 * Content-Type}. Por eso quien procese el archivo debe consultar {@link #head(String)} y rechazar
 * los que excedan su límite antes de leerlos.
 */
@Repository
public class FileStorageRepository {

  private static final int NOT_FOUND = 404;

  private final S3Client s3;
  private final S3Presigner presigner;
  private final String bucket;

  /**
   * Crea el repositorio.
   *
   * @param s3 cliente de S3
   * @param presigner generador de URLs prefirmadas
   * @param bucket nombre del bucket de archivos
   */
  public FileStorageRepository(
      S3Client s3, S3Presigner presigner, @Value("${app.aws.s3.bucket}") String bucket) {
    this.s3 = s3;
    this.presigner = presigner;
    this.bucket = bucket;
  }

  /**
   * URL prefirmada para subir un objeto con PUT.
   *
   * @param key clave del objeto
   * @param contentType {@code Content-Type} que el cliente debe enviar
   * @param ttl vigencia de la URL
   * @return la URL
   */
  public URL presignedPut(String key, String contentType, Duration ttl) {
    return presigner
        .presignPutObject(
            r ->
                r.signatureDuration(ttl)
                    .putObjectRequest(p -> p.bucket(bucket).key(key).contentType(contentType)))
        .url();
  }

  /**
   * URL prefirmada para descargar un objeto con GET.
   *
   * @param key clave del objeto
   * @param ttl vigencia de la URL
   * @return la URL
   */
  public URL presignedGet(String key, Duration ttl) {
    return presigner
        .presignGetObject(
            r -> r.signatureDuration(ttl).getObjectRequest(g -> g.bucket(bucket).key(key)))
        .url();
  }

  /**
   * Guarda un objeto.
   *
   * @param key clave del objeto
   * @param content contenido
   * @param contentType tipo de contenido
   */
  public void put(String key, byte[] content, String contentType) {
    s3.putObject(
        r -> r.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(content));
  }

  /**
   * Guarda un objeto con {@code Content-Disposition}, que S3 devuelve al descargarlo.
   *
   * @param key clave del objeto
   * @param content contenido
   * @param contentType tipo de contenido
   * @param contentDisposition valor de la cabecera {@code Content-Disposition}
   */
  public void put(String key, byte[] content, String contentType, String contentDisposition) {
    s3.putObject(
        r ->
            r.bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentDisposition(contentDisposition),
        RequestBody.fromBytes(content));
  }

  /**
   * Abre un objeto para lectura; el llamador debe cerrar el flujo.
   *
   * @param key clave del objeto
   * @return el contenido
   * @throws ResourceNotFoundException si el objeto no existe
   */
  public InputStream open(String key) {
    try {
      return s3.getObject(r -> r.bucket(bucket).key(key));
    } catch (NoSuchKeyException e) {
      throw new ResourceNotFoundException("El archivo no existe");
    }
  }

  /**
   * Tamaño de un objeto con HeadObject.
   *
   * @param key clave del objeto
   * @return tamaño en bytes, o vacío si no existe
   */
  public OptionalLong head(String key) {
    try {
      return OptionalLong.of(s3.headObject(r -> r.bucket(bucket).key(key)).contentLength());
    } catch (NoSuchKeyException e) {
      return OptionalLong.empty();
    } catch (S3Exception e) {
      if (e.statusCode() == NOT_FOUND) {
        return OptionalLong.empty();
      }
      throw e;
    }
  }

  /**
   * Borra un objeto; no falla si no existe.
   *
   * @param key clave del objeto
   */
  public void delete(String key) {
    s3.deleteObject(r -> r.bucket(bucket).key(key));
  }
}
