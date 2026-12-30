package com.urielhernandez.asistenciaqr.config;

import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Injectable clock so time-dependent logic can be tested with a fixed clock. */
@Configuration
public class ClockConfig {

  /**
   * UTC system clock.
   *
   * @return the clock
   */
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }

  /**
   * ULID generator based on the injected clock.
   *
   * @param clock the clock
   * @return the generator
   */
  @Bean
  public IdGenerator idGenerator(Clock clock) {
    return new IdGenerator(clock);
  }
}
