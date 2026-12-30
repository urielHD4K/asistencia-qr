package com.urielhernandez.asistenciaqr.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;

/** DynamoDB clients. The endpoint can be overridden per profile (DynamoDB Local). */
@Configuration
public class DynamoDbConfig {

  /**
   * Low-level DynamoDB client.
   *
   * @param region AWS region
   * @param endpoint optional endpoint override; blank uses the AWS default
   * @return the client
   */
  @Bean
  public DynamoDbClient dynamoDbClient(
      @Value("${app.aws.region}") String region,
      @Value("${app.aws.dynamodb.endpoint:}") String endpoint) {
    DynamoDbClientBuilder builder =
        DynamoDbClient.builder()
            .region(Region.of(region))
            .httpClientBuilder(UrlConnectionHttpClient.builder());
    if (!endpoint.isBlank()) {
      builder.endpointOverride(URI.create(endpoint));
    }
    return builder.build();
  }

  /**
   * Enhanced client used by repositories.
   *
   * @param client low-level client
   * @return the enhanced client
   */
  @Bean
  public DynamoDbEnhancedClient dynamoDbEnhancedClient(DynamoDbClient client) {
    return DynamoDbEnhancedClient.builder().dynamoDbClient(client).build();
  }
}
