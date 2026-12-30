package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.repository.RateLimitRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RateLimitServiceImplTest {
  private static final Instant NOW = Instant.parse("2026-01-10T15:00:59Z");
  private static final long MINUTE = NOW.getEpochSecond() / 60;
  private static final UUID DEVICE = UUID.fromString("3f1c2a4e-8b7d-4c1a-9e2f-0a1b2c3d4e5f");
  private final RateLimitRepository repository = mock(RateLimitRepository.class);
  private final RateLimitServiceImpl service =
      new RateLimitServiceImpl(repository, Clock.fixed(NOW, ZoneOffset.UTC), 10, 300);

  @Test
  void countsHashedDeviceAndHashedIpInCurrentMinute() {
    when(repository.increment(anyString(), anyLong())).thenReturn(10L);

    assertThatCode(() -> service.check("10.0.0.1", DEVICE)).doesNotThrowAnyException();

    verify(repository)
        .increment("DEV#" + RateLimitServiceImpl.sha256Hex(DEVICE.toString()), MINUTE);
    verify(repository).increment("IP#" + RateLimitServiceImpl.sha256Hex("10.0.0.1"), MINUTE);
  }

  @Test
  void rejectsDeviceAboveLimitWithoutConsumingIpBudget() {
    when(repository.increment(startsWith("DEV#"), anyLong())).thenReturn(11L);

    assertThatThrownBy(() -> service.check("10.0.0.1", DEVICE))
        .isInstanceOf(RateLimitExceededException.class);
    verify(repository, never()).increment(startsWith("IP#"), anyLong());
  }

  @Test
  void allowsManyDevicesBehindOneIpUpToIpCeiling() {
    when(repository.increment(startsWith("DEV#"), anyLong())).thenReturn(1L);
    when(repository.increment(startsWith("IP#"), anyLong())).thenReturn(300L, 301L);

    assertThatCode(() -> service.check("10.0.0.1", DEVICE)).doesNotThrowAnyException();
    assertThatThrownBy(() -> service.check("10.0.0.1", UUID.randomUUID()))
        .isInstanceOf(RateLimitExceededException.class);
  }

  @Test
  void withoutDeviceOnlyIpIsCounted() {
    when(repository.increment(anyString(), anyLong())).thenReturn(1L);

    service.check("10.0.0.1", null);

    verify(repository, never()).increment(startsWith("DEV#"), anyLong());
  }

  @Test
  void treatsNullOrBlankIpAsUnknown() {
    when(repository.increment(anyString(), anyLong())).thenReturn(1L);
    String unknown = "IP#" + RateLimitServiceImpl.sha256Hex("unknown");

    service.check(null, null);
    service.check("  ", null);

    verify(repository, times(2)).increment(unknown, MINUTE);
  }

  @Test
  void hashIsLowercaseHexSha256() {
    assertThat(RateLimitServiceImpl.sha256Hex("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
