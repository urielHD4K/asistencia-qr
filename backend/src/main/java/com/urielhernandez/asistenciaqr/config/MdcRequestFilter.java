package com.urielhernandez.asistenciaqr.config;

import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import com.amazonaws.services.lambda.runtime.Context;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/** Puts {@code requestId} and {@code path} in the MDC for the duration of each request. */
public class MdcRequestFilter extends OncePerRequestFilter {

  /** MDC key for the request id. */
  public static final String REQUEST_ID = "requestId";

  /** MDC key for the request path. */
  public static final String PATH = "path";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    MDC.put(REQUEST_ID, resolveRequestId(request));
    MDC.put(PATH, request.getRequestURI());
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove(REQUEST_ID);
      MDC.remove(PATH);
    }
  }

  static String resolveRequestId(HttpServletRequest request) {
    if (request.getAttribute(RequestReader.LAMBDA_CONTEXT_PROPERTY) instanceof Context ctx
        && ctx.getAwsRequestId() != null) {
      return ctx.getAwsRequestId();
    }
    if (request.getAttribute(RequestReader.HTTP_API_CONTEXT_PROPERTY)
            instanceof HttpApiV2ProxyRequestContext ctx
        && ctx.getRequestId() != null) {
      return ctx.getRequestId();
    }
    return UUID.randomUUID().toString();
  }
}
