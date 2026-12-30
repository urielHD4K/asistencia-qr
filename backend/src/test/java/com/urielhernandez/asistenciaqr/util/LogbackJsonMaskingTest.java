package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Verifica {@code logback-spring.xml} con el appender JSON real (requisitos 11.3 y 15.1). */
class LogbackJsonMaskingTest {
  private static final String UUID_TEXT = "123e4567-e89b-42d3-a456-426614174000";

  @Test
  void keepsRequestIdButMasksUuidIpAndEmailInMessage() throws Exception {
    PrintStream original = System.out;
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    LoggerContext ctx = new LoggerContext();
    ctx.setMDCAdapter(new LogbackMDCAdapter());
    try {
      System.setOut(new PrintStream(bytes, true, StandardCharsets.UTF_8));
      JoranConfigurator cfg = new JoranConfigurator();
      cfg.setContext(ctx);
      URL xml = getClass().getClassLoader().getResource("logback-spring.xml");
      cfg.doConfigure(xml);
      ctx.getMDCAdapter().put("requestId", UUID_TEXT);
      ctx.getMDCAdapter().put("path", "/groups/01HZX3K7Q8");
      ctx.getLogger("test.logger")
          .info(
              "dev "
                  + UUID_TEXT
                  + " 203.0.113.7 -- [x] \"GET /a HTTP/1.1\" 200 a@b.com 2001:db8::1");
    } finally {
      ctx.stop();
      System.setOut(original);
    }
    JsonNode json = new ObjectMapper().readTree(bytes.toString(StandardCharsets.UTF_8).trim());
    assertThat(json.get("requestId").asText()).isEqualTo(UUID_TEXT);
    assertThat(json.get("path").asText()).isEqualTo("/groups/01HZX3K7Q8");
    assertThat(json.get("logger").asText()).isEqualTo("test.logger");
    assertThat(json.get("message").asText())
        .isEqualTo("dev [DEVICE] [IP] -- [x] \"GET /a HTTP/1.1\" 200 [EMAIL] [IP]");
  }
}
