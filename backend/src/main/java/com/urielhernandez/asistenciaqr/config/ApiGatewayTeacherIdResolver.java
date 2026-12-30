package com.urielhernandez.asistenciaqr.config;

import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2AuthorizerMap;
import com.amazonaws.serverless.proxy.model.HttpApiV2JwtAuthorizer;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the {@code sub} claim that the API Gateway JWT authorizer already validated and placed in
 * the HTTP API request context.
 */
public class ApiGatewayTeacherIdResolver implements TeacherIdResolver {

  @Override
  public Optional<String> resolve(HttpServletRequest request) {
    if (!(request.getAttribute(RequestReader.HTTP_API_CONTEXT_PROPERTY)
        instanceof HttpApiV2ProxyRequestContext ctx)) {
      return Optional.empty();
    }
    HttpApiV2AuthorizerMap authorizer = ctx.getAuthorizer();
    if (authorizer == null || !authorizer.isJwt()) {
      return Optional.empty();
    }
    HttpApiV2JwtAuthorizer jwt = authorizer.getJwtAuthorizer();
    Map<String, String> claims = jwt == null ? null : jwt.getClaims();
    if (claims == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(claims.get("sub")).filter(s -> !s.isBlank());
  }
}
