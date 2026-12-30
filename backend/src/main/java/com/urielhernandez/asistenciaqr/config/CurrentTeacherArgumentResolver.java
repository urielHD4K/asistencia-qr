package com.urielhernandez.asistenciaqr.config;

import com.urielhernandez.asistenciaqr.controller.CurrentTeacher;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves {@link CurrentTeacher} parameters from the request attribute written by {@link
 * TeacherAuthenticationFilter}. A missing attribute means the route is not protected by the filter,
 * which is a programming error, so it fails with an {@link IllegalStateException} (500).
 */
public class CurrentTeacherArgumentResolver implements HandlerMethodArgumentResolver {

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(CurrentTeacher.class)
        && String.class.equals(parameter.getParameterType());
  }

  @Override
  public Object resolveArgument(
      MethodParameter parameter,
      ModelAndViewContainer mavContainer,
      NativeWebRequest webRequest,
      WebDataBinderFactory binderFactory) {
    Object teacherId =
        webRequest.getAttribute(
            TeacherAuthenticationFilter.TEACHER_ID_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    if (teacherId instanceof String id && !id.isBlank()) {
      return id;
    }
    throw new IllegalStateException("Teacher id missing; route not covered by the auth filter");
  }
}
