package com.urielhernandez.asistenciaqr.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2AuthorizerMap;
import com.amazonaws.serverless.proxy.model.HttpApiV2JwtAuthorizer;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TeacherIdResolverTest {

  private static MockHttpServletRequest requestWithSub(String sub) {
    HttpApiV2JwtAuthorizer jwt = new HttpApiV2JwtAuthorizer();
    jwt.setClaims(Map.of("sub", sub));
    HttpApiV2AuthorizerMap authorizer = new HttpApiV2AuthorizerMap();
    authorizer.putJwtAuthorizer(jwt);
    HttpApiV2ProxyRequestContext ctx = new HttpApiV2ProxyRequestContext();
    ctx.setAuthorizer(authorizer);
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/groups");
    request.setAttribute(RequestReader.HTTP_API_CONTEXT_PROPERTY, ctx);
    return request;
  }

  @Test
  void apiGatewayResolverReadsSubClaim() {
    assertThat(new ApiGatewayTeacherIdResolver().resolve(requestWithSub("abc-123")))
        .contains("abc-123");
  }

  @Test
  void apiGatewayResolverIgnoresDebugHeader() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/groups");
    request.addHeader(LocalTeacherIdResolver.DEBUG_USER_HEADER, "teacher-1");
    assertThat(new ApiGatewayTeacherIdResolver().resolve(request)).isEmpty();
  }

  @Test
  void localResolverUsesDebugHeaderAndPrefersApiGateway() {
    TeacherIdResolver local = new LocalTeacherIdResolver(new ApiGatewayTeacherIdResolver());
    MockHttpServletRequest headerOnly = new MockHttpServletRequest("GET", "/api/v1/groups");
    headerOnly.addHeader(LocalTeacherIdResolver.DEBUG_USER_HEADER, " teacher-1 ");
    assertThat(local.resolve(headerOnly)).contains("teacher-1");

    MockHttpServletRequest both = requestWithSub("from-jwt");
    both.addHeader(LocalTeacherIdResolver.DEBUG_USER_HEADER, "teacher-1");
    assertThat(local.resolve(both)).contains("from-jwt");

    MockHttpServletRequest blank = new MockHttpServletRequest("GET", "/api/v1/groups");
    blank.addHeader(LocalTeacherIdResolver.DEBUG_USER_HEADER, "  ");
    assertThat(local.resolve(blank)).isEmpty();
  }

  private final ObjectMapper mapper =
      new ObjectMapper()
          .registerModule(new JavaTimeModule())
          .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-29T15:04:05Z"), ZoneOffset.UTC);
  private final TeacherAuthenticationFilter filter =
      new TeacherAuthenticationFilter(new ApiGatewayTeacherIdResolver(), mapper, clock);

  @Test
  void filterRejectsMissingTeacherWithStandardError() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/groups");
    MockHttpServletResponse response = new MockHttpServletResponse();
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, response, chain);

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(chain.getRequest()).isNull();
    JsonNode body = mapper.readTree(response.getContentAsString());
    assertThat(body.get("status").asInt()).isEqualTo(401);
    assertThat(body.get("error").asText()).isEqualTo("Unauthorized");
    assertThat(body.get("code").asText()).isEqualTo("UNAUTHORIZED");
    assertThat(body.get("path").asText()).isEqualTo("/api/v1/groups");
    assertThat(body.get("timestamp").asText()).isEqualTo("2026-12-29T15:04:05Z");
    assertThat(body.get("message").asText()).isNotBlank();
    assertThat(body.has("fieldErrors")).isFalse();
  }

  @Test
  void filterStoresTeacherIdAndContinues() throws Exception {
    MockHttpServletRequest request = requestWithSub("abc-123");
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, new MockHttpServletResponse(), chain);

    assertThat(chain.getRequest()).isNotNull();
    assertThat(request.getAttribute(TeacherAuthenticationFilter.TEACHER_ID_ATTRIBUTE))
        .isEqualTo("abc-123");
  }

  @Test
  void filterSkipsPublicRoutesAndPreflight() throws Exception {
    for (MockHttpServletRequest request :
        new MockHttpServletRequest[] {
          new MockHttpServletRequest("POST", "/api/v1/public/attendance"),
          new MockHttpServletRequest("OPTIONS", "/api/v1/groups")
        }) {
      MockFilterChain chain = new MockFilterChain();
      MockHttpServletResponse response = new MockHttpServletResponse();
      filter.doFilter(request, response, chain);
      assertThat(response.getStatus()).isEqualTo(200);
      assertThat(chain.getRequest()).isNotNull();
    }
  }
}
