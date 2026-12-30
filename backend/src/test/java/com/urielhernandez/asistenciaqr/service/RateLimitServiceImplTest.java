package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.exception.RateLimitExceededException;
import com.urielhernandez.asistenciaqr.repository.RateLimitRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RateLimitServiceImplTest {
  private static final Instant NOW = Instant.parse("2026-01-10T15:00:59Z");
  private final RateLimitRepository repository = mock(RateLimitRepository.class);
  private final RateLimitServiceImpl service =
      new RateLimitServiceImpl(repository, Clock.fixed(NOW, ZoneOffset.UTC), 10);

  @Test
  void allowsUpToLimitUsingHashedIpAndCurrentMinute() {
    when(repository.increment(anyString(), anyLong())).thenReturn(10L);

    assertThatCode(() -> service.check("10.0.0.1")).doesNotThrowAnyException();

    verify(repository)
        .increment(RateLimitServiceImpl.sha256Hex("10.0.0.1"), NOW.getEpochSecond() / 60);
  }

  @Test
  void rejectsAboveLimit() {
    when(repository.increment(anyString(), anyLong())).thenReturn(11L);

    assertThatThrownBy(() -> service.check("10.0.0.1"))
        .isInstanceOf(RateLimitExceededException.class);
  }

  @Test
  void treatsNullOrBlankIpAsUnknown() {
    when(repository.increment(anyString(), anyLong())).thenReturn(1L);
    String unknown = RateLimitServiceImpl.sha256Hex("unknown");

    service.check(null);
    service.check("  ");

    verify(repository, org.mockito.Mockito.times(2)).increment(unknown, NOW.getEpochSecond() / 60);
  }

  @Test
  void hashIsLowercaseHexSha256() {
    assertThat(RateLimitServiceImpl.sha256Hex("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
