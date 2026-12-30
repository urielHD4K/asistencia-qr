package com.urielhernandez.asistenciaqr.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Genera imágenes PNG de códigos QR con ZXing. */
@Component
public class QrImageGenerator {

  private static final Map<EncodeHintType, Object> HINTS =
      Map.of(
          EncodeHintType.CHARACTER_SET,
          StandardCharsets.UTF_8.name(),
          EncodeHintType.ERROR_CORRECTION,
          ErrorCorrectionLevel.M,
          EncodeHintType.MARGIN,
          2);

  /**
   * Codifica un contenido como QR y devuelve el PNG en base64.
   *
   * @param content texto a codificar
   * @param size lado de la imagen en píxeles
   * @return PNG codificado en base64 estándar
   * @throws IllegalArgumentException si el contenido es vacío o el tamaño no es positivo
   */
  public String toPngBase64(String content, int size) {
    if (content == null || content.isEmpty() || size <= 0) {
      throw new IllegalArgumentException("Contenido o tamaño de QR inválido");
    }
    try {
      BitMatrix matrix =
          new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, HINTS);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      MatrixToImageWriter.writeToStream(matrix, "PNG", out);
      return Base64.getEncoder().encodeToString(out.toByteArray());
    } catch (WriterException | IOException e) {
      throw new IllegalStateException("No se pudo generar el QR", e);
    }
  }
}
