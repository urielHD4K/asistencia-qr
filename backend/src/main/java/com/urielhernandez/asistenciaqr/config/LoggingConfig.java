package com.urielhernandez.asistenciaqr.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Registers the MDC filter right after CORS so every log line carries the request context. */
@Configuration
public class LoggingConfig {

  /**
   * MDC filter registration.
   *
   * @return the registration
   */
  @Bean
  public FilterRegistrationBean<MdcRequestFilter> mdcRequestFilter() {
    FilterRegistrationBean<MdcRequestFilter> registration =
        new FilterRegistrationBean<>(new MdcRequestFilter());
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
    return registration;
  }
}
