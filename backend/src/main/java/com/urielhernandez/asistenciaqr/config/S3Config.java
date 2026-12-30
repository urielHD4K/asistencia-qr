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

  /**
   * Creates the configuration.
   *
   * @param region AWS region
   * @param endpoint optional endpoint override; blank uses the AWS default
   */
  public S3Config(
      @Value("${app.aws.region}") String region,
      @Value("${app.aws.s3.endpoint:}") String endpoint) {
    this.region = Region.of(region);
    this.endpoint = endpoint;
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
    if (!endpoint.isBlank()) {
      builder.endpointOverride(URI.create(endpoint));
    }
    return builder.build();
  }

  private S3Configuration serviceConfiguration() {
    // Emulators such as S3Mock need path-style URLs.
    return S3Configuration.builder().pathStyleAccessEnabled(!endpoint.isBlank()).build();
  }
}
