package com.urielhernandez.asistenciaqr.config;

import com.urielhernandez.asistenciaqr.controller.CurrentTeacher;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers {@link CurrentTeacherArgumentResolver} and {@link ClientIpResolver} so controllers can
 * use {@link CurrentTeacher} and {@code ClientIp}.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

  @Override
  public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(new CurrentTeacherArgumentResolver());
    resolvers.add(new ClientIpResolver());
  }
}
