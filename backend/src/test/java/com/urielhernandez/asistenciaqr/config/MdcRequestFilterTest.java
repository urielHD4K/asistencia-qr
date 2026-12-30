package com.urielhernandez.asistenciaqr.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import com.amazonaws.services.lambda.runtime.Context;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class MdcRequestFilterTest {

  private final MdcRequestFilter filter = new MdcRequestFilter();

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  private Map<String, String> captureMdc(MockHttpServletRequest request) throws Exception {
    Map<String, String> seen = new HashMap<>();
    filter.doFilter(
        request,
        new MockHttpServletResponse(),
        (req, res) -> {
          seen.put("requestId", MDC.get(MdcRequestFilter.REQUEST_ID));
          seen.put("path", MDC.get(MdcRequestFilter.PATH));
        });
    return seen;
  }

  @Test
  void putsApiGatewayRequestIdAndPathAndCleansUp() throws Exception {
    HttpApiV2ProxyRequestContext ctx = new HttpApiV2ProxyRequestContext();
    ctx.setRequestId("req-42");
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/groups");
    request.setAttribute(RequestReader.HTTP_API_CONTEXT_PROPERTY, ctx);

    Map<String, String> seen = captureMdc(request);

    assertThat(seen).containsEntry("requestId", "req-42").containsEntry("path", "/api/v1/groups");
    assertThat(MDC.get(MdcRequestFilter.REQUEST_ID)).isNull();
    assertThat(MDC.get(MdcRequestFilter.PATH)).isNull();
  }

  @Test
  void generatesRequestIdOutsideLambda() throws Exception {
    Map<String, String> seen = captureMdc(new MockHttpServletRequest("GET", "/x"));

    assertThat(UUID.fromString(seen.get("requestId"))).isNotNull();
  }

  @Test
  void keepsLambdaContextSetByHandlerAndRestoresItAfterTheChain() throws Exception {
    MdcRequestFilter.putLambdaContext(event("/api/v1/groups"), lambdaContext("aws-req-1"));

    Map<String, String> seen = captureMdc(new MockHttpServletRequest("GET", "/other"));

    assertThat(seen)
        .containsEntry("requestId", "aws-req-1")
        .containsEntry("path", "/api/v1/groups");
    assertThat(MDC.get(MdcRequestFilter.REQUEST_ID)).isEqualTo("aws-req-1");
    MdcRequestFilter.clearLambdaContext();
    assertThat(MDC.get(MdcRequestFilter.REQUEST_ID)).isNull();
    assertThat(MDC.get(MdcRequestFilter.PATH)).isNull();
  }

  @Test
  void ignoresMalformedEvent() {
    MdcRequestFilter.putLambdaContext("not json".getBytes(StandardCharsets.UTF_8), null);

    assertThat(MDC.get(MdcRequestFilter.REQUEST_ID)).isNull();
    assertThat(MDC.get(MdcRequestFilter.PATH)).isNull();
  }

  @Test
  @SuppressWarnings("unchecked")
  void lineLoggedDuringLambdaRequestCarriesAllFieldsInRealJsonLayout() throws Exception {
    LoggerContext ctx = new LoggerContext();
    ctx.setMDCAdapter(MDC.getMDCAdapter());
    JoranConfigurator configurator = new JoranConfigurator();
    configurator.setContext(ctx);
    configurator.doConfigure(getClass().getResource("/logback-spring.xml"));
    var appender = (OutputStreamAppender<ILoggingEvent>) ctx.getLogger("ROOT").getAppender("JSON");
    var logger = ctx.getLogger("com.amazonaws.serverless.proxy.internal.LambdaContainerHandler");

    MdcRequestFilter.putLambdaContext(event("/api/v1/groups"), lambdaContext("aws-req-7"));
    String line;
    try {
      var event = new LoggingEvent("x", logger, Level.INFO, "container line", null, null);
      line = new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
    } finally {
      MdcRequestFilter.clearLambdaContext();
      ctx.stop();
    }

    JsonNode json = new ObjectMapper().readTree(line);
    assertThat(json.has("timestamp")).isTrue();
    assertThat(json.get("level").asText()).isEqualTo("INFO");
    assertThat(json.get("logger").asText())
        .isEqualTo("com.amazonaws.serverless.proxy.internal.LambdaContainerHandler");
    assertThat(json.get("message").asText()).isEqualTo("container line");
    assertThat(json.get("requestId").asText()).isEqualTo("aws-req-7");
    assertThat(json.get("path").asText()).isEqualTo("/api/v1/groups");
  }

  private static byte[] event(String rawPath) {
    return ("{\"version\":\"2.0\",\"rawPath\":\"" + rawPath + "\"}")
        .getBytes(StandardCharsets.UTF_8);
  }

  private static Context lambdaContext(String awsRequestId) {
    Context context = mock(Context.class);
    when(context.getAwsRequestId()).thenReturn(awsRequestId);
    return context;
  }
}
