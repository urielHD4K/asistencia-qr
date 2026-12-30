package com.urielhernandez.asistenciaqr.config;

import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import com.amazonaws.services.lambda.runtime.Context;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts {@code requestId} and {@code path} in the MDC for the duration of each request.
 *
 * <p>On Lambda the handler already sets both keys before the container runs (see {@link
 * #putLambdaContext}), so lines written by the container library outside the filter chain carry
 * them too; this filter then keeps those values and restores them when it returns.
 */
public class MdcRequestFilter extends OncePerRequestFilter {

  /** MDC key for the request id. */
  public static final String REQUEST_ID = "requestId";

  /** MDC key for the request path. */
  public static final String PATH = "path";

  private static final ObjectMapper MAPPER = new ObjectMapper();

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String previousId = MDC.get(REQUEST_ID);
    String previousPath = MDC.get(PATH);
    MDC.put(REQUEST_ID, previousId != null ? previousId : resolveRequestId(request));
    MDC.put(PATH, previousPath != null ? previousPath : request.getRequestURI());
    try {
      chain.doFilter(request, response);
    } finally {
      restore(REQUEST_ID, previousId);
      restore(PATH, previousPath);
    }
  }

  /**
   * Puts the Lambda request id and the event's {@code rawPath} in the MDC. Call {@link
   * #clearLambdaContext} when the invocation ends.
   *
   * @param event raw API Gateway HTTP API (v2) event
   * @param context Lambda context, may be null
   */
  public static void putLambdaContext(byte[] event, Context context) {
    if (context != null && context.getAwsRequestId() != null) {
      MDC.put(REQUEST_ID, context.getAwsRequestId());
    }
    try {
      JsonNode rawPath = MAPPER.readTree(event).path("rawPath");
      if (rawPath.isTextual()) {
        MDC.put(PATH, rawPath.asText());
      }
    } catch (IOException | RuntimeException e) {
      // Malformed event: the container reports it; logging context is best effort.
    }
  }

  /** Removes the keys set by {@link #putLambdaContext}. */
  public static void clearLambdaContext() {
    MDC.remove(REQUEST_ID);
    MDC.remove(PATH);
  }

  private static void restore(String key, String previous) {
    if (previous == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, previous);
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
