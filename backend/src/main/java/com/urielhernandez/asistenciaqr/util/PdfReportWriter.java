package com.urielhernandez.asistenciaqr.util;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Objects;

/**
 * Genera el reporte de asistencia en PDF con OpenPDF.
 *
 * <p>Página carta horizontal con título, encabezado (grupo, materia, periodo, rango, generado),
 * tabla por alumno con las columnas de {@link XlsxReportWriter#SUMMARY_COLUMNS} y una fila final
 * con el porcentaje del grupo. Usa Helvetica con codificación Cp1252 para acentos y ñ. Los alumnos
 * con porcentaje menor a {@value #LOW_THRESHOLD} se resaltan en rojo. Los textos de rango y fechas
 * se delegan en {@link XlsxReportWriter} para que ambos formatos coincidan.
 */
public final class PdfReportWriter {

  /** Título del documento. */
  public static final String TITLE = "Reporte de asistencia";

  /** Umbral (porcentaje) bajo el cual se resalta al alumno. */
  public static final double LOW_THRESHOLD = 80.0;

  private static final float TITLE_SIZE = 16f;
  private static final float BODY_SIZE = 10f;
  private static final float SPACING = 8f;
  private static final float[] WIDTHS = {2f, 5f, 1.3f, 1.3f, 1.3f, 1.5f, 1.3f, 1.7f};
  private static final Color LOW_COLOR = new Color(200, 0, 0);

  private final XlsxReportWriter format;

  /** Crea un writer con la zona {@link XlsxReportWriter#DEFAULT_ZONE}. */
  public PdfReportWriter() {
    this(XlsxReportWriter.DEFAULT_ZONE);
  }

  /**
   * Crea un writer que formatea las fechas en la zona indicada.
   *
   * @param zone zona horaria
   */
  public PdfReportWriter(ZoneId zone) {
    this.format = new XlsxReportWriter(zone);
  }

  /**
   * Genera el PDF.
   *
   * @param data datos del reporte
   * @return bytes del documento
   */
  public byte[] write(ReportData data) {
    Objects.requireNonNull(data, "data");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    Document doc = new Document(PageSize.LETTER.rotate());
    try {
      PdfWriter.getInstance(doc, out);
      doc.open();
      Font title = font(Font.BOLD, TITLE_SIZE, Color.BLACK);
      final Font bold = font(Font.BOLD, BODY_SIZE, Color.BLACK);
      Font body = font(Font.NORMAL, BODY_SIZE, Color.BLACK);
      final Font low = font(Font.NORMAL, BODY_SIZE, LOW_COLOR);
      doc.add(new Paragraph(TITLE, title));
      doc.add(new Paragraph("Grupo: " + data.groupName(), body));
      doc.add(new Paragraph("Materia: " + data.subject(), body));
      doc.add(new Paragraph("Periodo: " + data.period(), body));
      doc.add(new Paragraph("Rango: " + format.describeRange(data.range()), body));
      doc.add(new Paragraph("Generado: " + format.formatDateTime(data.generatedAt()), body));
      PdfPTable table = new PdfPTable(WIDTHS);
      table.setWidthPercentage(100f);
      table.setSpacingBefore(SPACING);
      table.setHeaderRows(1);
      for (String c : XlsxReportWriter.SUMMARY_COLUMNS) {
        table.addCell(cell(c, bold));
      }
      for (StudentAttendance s : data.summary().students()) {
        Font f = s.percentage() != null && s.percentage() < LOW_THRESHOLD ? low : body;
        table.addCell(cell(s.matricula(), f));
        table.addCell(cell(s.name(), f));
        table.addCell(cell(String.valueOf(s.present()), f));
        table.addCell(cell(String.valueOf(s.late()), f));
        table.addCell(cell(String.valueOf(s.absent()), f));
        table.addCell(cell(String.valueOf(s.excused()), f));
        table.addCell(cell(String.valueOf(s.applicableSessions()), f));
        table.addCell(cell(percent(s.percentage()), f));
      }
      PdfPCell label = cell(XlsxReportWriter.GROUP_ROW_LABEL, bold);
      label.setColspan(WIDTHS.length - 1);
      table.addCell(label);
      table.addCell(cell(percent(data.summary().groupPercentage()), bold));
      doc.add(table);
    } catch (DocumentException e) {
      throw new IllegalStateException("No se pudo generar el PDF", e);
    } finally {
      doc.close();
    }
    return out.toByteArray();
  }

  /**
   * Formatea un porcentaje con un decimal.
   *
   * @param value porcentaje o {@code null}
   * @return texto como {@code 85.5%}, o vacío si es {@code null}
   */
  static String percent(Double value) {
    return value == null ? "" : String.format(Locale.ROOT, "%.1f%%", value);
  }

  private static Font font(int style, float size, Color color) {
    return FontFactory.getFont(FontFactory.HELVETICA, BaseFont.CP1252, false, size, style, color);
  }

  private static PdfPCell cell(String text, Font font) {
    PdfPCell c = new PdfPCell(new Phrase(text, font));
    c.setVerticalAlignment(Element.ALIGN_MIDDLE);
    return c;
  }
}
