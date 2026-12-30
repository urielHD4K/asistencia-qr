package com.urielhernandez.asistenciaqr.repository;

import com.urielhernandez.asistenciaqr.exception.ConflictException;
import java.util.function.Supplier;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/** Traduce los fallos de condición del SDK a {@link ConflictException}. */
final class DynamoDbErrors {

  private static final String CONDITIONAL_FAILED = "ConditionalCheckFailed";

  private DynamoDbErrors() {}

  /** Ejecuta la operación y traduce fallos de condición. */
  static <T> T translate(Supplier<T> operation, String conflictMessage) {
    try {
      return operation.get();
    } catch (ConditionalCheckFailedException e) {
      throw new ConflictException(conflictMessage);
    } catch (TransactionCanceledException e) {
      if (isConditionFailure(e)) {
        throw new ConflictException(conflictMessage);
      }
      throw e;
    }
  }

  /** Variante sin resultado de {@link #translate(Supplier, String)}. */
  static void run(Runnable operation, String conflictMessage) {
    translate(
        () -> {
          operation.run();
          return null;
        },
        conflictMessage);
  }

  /** Indica si alguna razón de cancelación es un fallo de condición. */
  static boolean isConditionFailure(TransactionCanceledException e) {
    return e.hasCancellationReasons()
        && e.cancellationReasons().stream()
            .map(CancellationReason::code)
            .anyMatch(CONDITIONAL_FAILED::equals);
  }
}
