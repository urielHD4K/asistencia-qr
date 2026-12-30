package com.urielhernandez.asistenciaqr.config;

import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2HttpContext;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import com.urielhernandez.asistenciaqr.controller.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves {@link ClientIp} parameters: the client IP used by the attendance rate limit.
 *
 * <p>Behind API Gateway the IP comes from {@code requestContext.http.sourceIp}, which API Gateway
 * takes from the connection and the client cannot forge. Outside Lambda (local profile, tests) it
 * falls back to {@link HttpServletRequest#getRemoteAddr()}. {@code X-Forwarded-For} is never read:
 * without a trusted proxy in front, any client could set it and evade the limit.
 */
public class ClientIpResolver implements HandlerMethodArgumentResolver {

  /**
   * Resolves the client IP.
   *
   * @param request incoming request
   * @return the client IP, never {@code null}
   */
  public String resolve(HttpServletRequest request) {
    if (request.getAttribute(RequestReader.HTTP_API_CONTEXT_PROPERTY)
        instanceof HttpApiV2ProxyRequestContext ctx) {
      HttpApiV2HttpContext http = ctx.getHttp();
      if (http != null && http.getSourceIp() != null && !http.getSourceIp().isBlank()) {
        return http.getSourceIp();
      }
    }
    String remote = request.getRemoteAddr();
    return remote == null ? "unknown" : remote;
  }

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(ClientIp.class)
        && String.class.equals(parameter.getParameterType());
  }

  @Override
  public Object resolveArgument(
      MethodParameter parameter,
      ModelAndViewContainer mavContainer,
      NativeWebRequest webRequest,
      WebDataBinderFactory binderFactory) {
    return resolve(webRequest.getNativeRequest(HttpServletRequest.class));
  }
}
