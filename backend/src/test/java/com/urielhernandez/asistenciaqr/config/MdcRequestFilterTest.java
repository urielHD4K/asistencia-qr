package com.urielhernandez.asistenciaqr.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.amazonaws.serverless.proxy.RequestReader;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequestContext;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class MdcRequestFilterTest {

  private final MdcRequestFilter filter = new MdcRequestFilter();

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
}
