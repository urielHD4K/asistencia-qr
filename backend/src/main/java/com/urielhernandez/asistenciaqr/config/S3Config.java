package com.urielhernandez.asistenciaqr.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** S3 client and presigner. The endpoint can be overridden per profile (S3Mock). */
@Configuration
public class S3Config {

  private final Region region;
  private final String endpoint;
  private final String publicEndpoint;

  /**
   * Creates the configuration.
   *
   * @param region AWS region
   * @param endpoint optional endpoint override; blank uses the AWS default
   * @param publicEndpoint optional endpoint used only in presigned URLs, for clients outside the
   *     network where {@code endpoint} resolves (e.g. the browser with docker compose); blank falls
   *     back to {@code endpoint}
   */
  public S3Config(
      @Value("${app.aws.region}") String region,
      @Value("${app.aws.s3.endpoint:}") String endpoint,
      @Value("${app.aws.s3.public-endpoint:}") String publicEndpoint) {
    this.region = Region.of(region);
    this.endpoint = endpoint;
    this.publicEndpoint = publicEndpoint.isBlank() ? endpoint : publicEndpoint;
  }

  /**
   * S3 client.
   *
   * @return the client
   */
  @Bean
  public S3Client s3Client() {
    S3ClientBuilder builder =
        S3Client.builder()
            .region(region)
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .serviceConfiguration(serviceConfiguration());
    if (!endpoint.isBlank()) {
      builder.endpointOverride(URI.create(endpoint));
    }
    return builder.build();
  }

  /**
   * Presigner for upload and download URLs.
   *
   * @return the presigner
   */
  @Bean(destroyMethod = "close")
  public S3Presigner s3Presigner() {
    S3Presigner.Builder builder =
        S3Presigner.builder().region(region).serviceConfiguration(serviceConfiguration());
    if (!publicEndpoint.isBlank()) {
      builder.endpointOverride(URI.create(publicEndpoint));
    }
    return builder.build();
  }

  private S3Configuration serviceConfiguration() {
    // Emulators such as S3Mock need path-style URLs.
    return S3Configuration.builder().pathStyleAccessEnabled(!endpoint.isBlank()).build();
  }
}
