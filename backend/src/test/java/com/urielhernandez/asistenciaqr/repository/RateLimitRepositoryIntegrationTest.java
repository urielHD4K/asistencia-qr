package com.urielhernandez.asistenciaqr.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class RateLimitRepositoryIntegrationTest extends DynamoDbIntegrationTest {

  @Test
  void incrementsPerMinuteAndSetsExpiry() {
    RateLimitRepository repository = rateLimitRepository();

    assertThat(repository.increment("abc", 100)).isEqualTo(1);
    assertThat(repository.increment("abc", 100)).isEqualTo(2);
    assertThat(repository.increment("abc", 101)).isEqualTo(1);
    assertThat(repository.increment("def", 100)).isEqualTo(1);

    Map<String, AttributeValue> item =
        scanAll().stream()
            .filter(i -> i.get("PK").s().equals("RATE#abc") && i.get("SK").s().equals("100"))
            .findFirst()
            .orElseThrow();
    assertThat(item.get("count").n()).isEqualTo("2");
    assertThat(item.get("expiresAt").n()).isEqualTo(Long.toString(100 * 60 + 120));
  }
}
