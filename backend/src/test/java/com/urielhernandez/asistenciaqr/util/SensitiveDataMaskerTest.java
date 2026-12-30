package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SensitiveDataMaskerTest {

  @Test
  void masksEachKindOfValue() {
    String in =
        "alta matricula=A01234567 correo ana@uni.mx device 3f2b8c1e-9d4a-4b6f-8a2e-1c3d5e7f9a0b"
            + " token eyJ2IjoxLCJzaWQiOiIx.c2lnbmF0dXJlLXZhbHVlLXg";
    assertThat(SensitiveDataMasker.mask(in))
        .isEqualTo("alta matricula=***67 correo [EMAIL] device [DEVICE] token [TOKEN]");
  }

  @Test
  void leavesOrdinaryTextAndNullUntouched() {
    assertThat(SensitiveDataMasker.mask("logger.name abc A0123"))
        .isEqualTo("logger.name abc A0123");
    assertThat(SensitiveDataMasker.mask(null)).isNull();
  }

  @Test
  @SuppressWarnings("unchecked")
  void realLogbackConfigurationWritesMaskedJson() throws Exception {
    LoggerContext ctx = new LoggerContext();
    ctx.setMDCAdapter(new ch.qos.logback.classic.util.LogbackMDCAdapter());
    JoranConfigurator configurator = new JoranConfigurator();
    configurator.setContext(ctx);
    configurator.doConfigure(getClass().getResource("/logback-spring.xml"));

    var appender = (OutputStreamAppender<ILoggingEvent>) ctx.getLogger("ROOT").getAppender("JSON");
    var logger = ctx.getLogger("test");
    var event =
        new LoggingEvent(
            "x",
            logger,
            Level.INFO,
            "registro {} de {}",
            null,
            new Object[] {"studentId=A01234567", "ana@uni.mx"});

    String json = new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
    ctx.stop();

    assertThat(json)
        .contains("\"message\":\"registro studentId=***67 de [EMAIL]\"")
        .doesNotContain("A01234567")
        .doesNotContain("ana@uni.mx");
  }
}
