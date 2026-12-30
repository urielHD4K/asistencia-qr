package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.CsvUpload;
import com.urielhernandez.asistenciaqr.repository.Keys;
import java.time.Instant;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Ítem {@code GROUP#gid / UPLOAD#uploadId} con la clave S3 y TTL de una carga CSV. */
@DynamoDbBean
public class CsvUploadItem extends BaseItem {

  private String s3Key;

  /**
   * Construye el ítem.
   *
   * @param upload carga
   * @return ítem con sus claves
   */
  public static CsvUploadItem from(CsvUpload upload) {
    CsvUploadItem item = new CsvUploadItem();
    item.setPk(Keys.group(upload.groupId()));
    item.setSk(Keys.upload(upload.uploadId()));
    item.setS3Key(upload.s3Key());
    item.setExpiresAt(upload.expiresAt().getEpochSecond());
    return item;
  }

  /**
   * Convierte a dominio.
   *
   * @return la carga
   */
  public CsvUpload toDomain() {
    return new CsvUpload(
        getPk().substring(Keys.GROUP.length()),
        getSk().substring(Keys.UPLOAD.length()),
        s3Key,
        Instant.ofEpochSecond(getExpiresAt()));
  }

  public String getS3Key() {
    return s3Key;
  }

  public void setS3Key(String s3Key) {
    this.s3Key = s3Key;
  }
}
