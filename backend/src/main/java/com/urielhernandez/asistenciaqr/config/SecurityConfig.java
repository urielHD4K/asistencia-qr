package com.urielhernandez.asistenciaqr.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;

/**
 * Teacher authentication. API Gateway validates the Cognito JWT; the application only reads the
 * {@code sub} claim. The {@code X-Debug-User} header is honored only in the {@code local} profile.
 */
@Configuration
public class SecurityConfig {

  /**
   * Resolver for deployed environments.
   *
   * @return the resolver
   */
  @Bean
  @Profile("!local")
  public TeacherIdResolver teacherIdResolver() {
    return new ApiGatewayTeacherIdResolver();
  }

  /**
   * Resolver for the {@code local} profile.
   *
   * @return the resolver
   */
  @Bean
  @Profile("local")
  public TeacherIdResolver localTeacherIdResolver() {
    return new LocalTeacherIdResolver(new ApiGatewayTeacherIdResolver());
  }

  /**
   * Authentication filter registration, after CORS and MDC.
   *
   * @param resolver teacher id resolver
   * @param objectMapper JSON mapper
   * @param clock clock
   * @return the registration
   */
  @Bean
  public FilterRegistrationBean<TeacherAuthenticationFilter> teacherAuthenticationFilter(
      TeacherIdResolver resolver, ObjectMapper objectMapper, Clock clock) {
    FilterRegistrationBean<TeacherAuthenticationFilter> registration =
        new FilterRegistrationBean<>(
            new TeacherAuthenticationFilter(resolver, objectMapper, clock));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
    return registration;
  }
}
