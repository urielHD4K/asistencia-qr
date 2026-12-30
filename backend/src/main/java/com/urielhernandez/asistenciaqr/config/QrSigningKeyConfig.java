package com.urielhernandez.asistenciaqr.config;

import com.urielhernandez.asistenciaqr.util.QrSigningKey;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;

/**
 * Loads the QR signing key at startup (before the SnapStart snapshot). In AWS it comes from SSM
 * Parameter Store (SecureString); in the {@code local} profile from {@code app.qr.signing-key}.
 * Startup fails if the key is missing or shorter than 32 bytes.
 */
@Configuration
public class QrSigningKeyConfig {

  /**
   * Key from SSM Parameter Store.
   *
   * @param region AWS region
   * @param parameterName SecureString parameter name
   * @return the signing key
   */
  @Bean
  @Profile("!local")
  public QrSigningKey ssmQrSigningKey(
      @Value("${app.aws.region}") String region,
      @Value("${app.qr.signing-key-parameter:}") String parameterName) {
    if (parameterName.isBlank()) {
      throw new IllegalStateException("Falta app.qr.signing-key-parameter");
    }
    try (SsmClient ssm =
        SsmClient.builder()
            .region(Region.of(region))
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build()) {
      String value =
          ssm.getParameter(
                  GetParameterRequest.builder().name(parameterName).withDecryption(true).build())
              .parameter()
              .value();
      return toKey(value);
    }
  }

  /**
   * Key from configuration for local development.
   *
   * @param value key text
   * @return the signing key
   */
  @Bean
  @Profile("local")
  public QrSigningKey localQrSigningKey(@Value("${app.qr.signing-key:}") String value) {
    return toKey(value);
  }

  static QrSigningKey toKey(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("No hay clave de firma del QR configurada");
    }
    return new QrSigningKey(value.getBytes(StandardCharsets.UTF_8));
  }
}
