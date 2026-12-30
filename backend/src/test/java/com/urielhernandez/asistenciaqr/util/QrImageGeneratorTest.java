package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class QrImageGeneratorTest {

  private final QrImageGenerator generator = new QrImageGenerator();

  @Test
  void pngDecodesBackToContent() throws Exception {
    String content = "http://localhost:5173/r?t=eyJ2IjoxfQ.c2lnbmF0dXJl";
    byte[] png = Base64.getDecoder().decode(generator.toPngBase64(content, 300));
    BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));

    assertThat(image.getWidth()).isEqualTo(300);
    String decoded =
        new QRCodeReader()
            .decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image))))
            .getText();
    assertThat(decoded).isEqualTo(content);
  }

  @Test
  void rejectsInvalidInput() {
    assertThatThrownBy(() -> generator.toPngBase64("", 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> generator.toPngBase64(null, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> generator.toPngBase64("x", 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
