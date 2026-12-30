package com.urielhernandez.asistenciaqr.util;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Genera el reporte de asistencia en formato XLSX con Apache POI.
 *
 * <p>Hoja {@value #SUMMARY_SHEET}: filas de encabezado (grupo, materia, periodo, rango, generado),
 * una fila en blanco, la fila de títulos de la tabla, una fila por alumno y una fila final con el
 * porcentaje del grupo. Hoja {@value #DETAIL_SHEET}: títulos (matrícula, nombre y una columna por
 * sesión con su fecha de inicio) y una fila por alumno con la etiqueta del estado, vacía si la
 * sesión no le aplica.
 *
 * <p>Las fechas se formatean en la zona indicada al construir el writer ({@code
 * America/Mexico_City} por omisión). Los anchos de columna son fijos para no depender de fuentes
 * del sistema ({@code autoSizeColumn} falla en Lambda).
 */
public final class XlsxReportWriter {

  /** Nombre de la hoja de resumen. */
  public static final String SUMMARY_SHEET = "Resumen";

  /** Nombre de la hoja de detalle. */
  public static final String DETAIL_SHEET = "Detalle";

  /** Zona horaria por omisión. */
  public static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Mexico_City");

  /** Texto del rango cuando no tiene límites. */
  public static final String WHOLE_PERIOD = "Todo el periodo";

  /** Fila (base 0) de títulos de la tabla de resumen. */
  public static final int SUMMARY_TABLE_HEADER_ROW = 6;

  /** Títulos de la tabla de resumen. */
  public static final List<String> SUMMARY_COLUMNS =
      List.of(
          "Matrícula",
          "Nombre",
          "Presente",
          "Retardo",
          "Ausente",
          "Justificado",
          "Sesiones",
          "% Asistencia");

  /** Etiqueta de la fila final con el porcentaje del grupo. */
  public static final String GROUP_ROW_LABEL = "% del grupo";

  private static final int CHAR_WIDTH = 256;
  private static final int NAME_WIDTH = 40;
  private static final int ID_WIDTH = 16;
  private static final int NUMBER_WIDTH = 13;
  private static final int SESSION_WIDTH = 18;

  private final ZoneId zone;
  private final DateTimeFormatter dateTimeFormat;
  private final DateTimeFormatter dateFormat;

  /** Crea un writer con la zona {@link #DEFAULT_ZONE}. */
  public XlsxReportWriter() {
    this(DEFAULT_ZONE);
  }

  /**
   * Crea un writer que formatea las fechas en la zona indicada.
   *
   * @param zone zona horaria para las fechas del reporte
   */
  public XlsxReportWriter(ZoneId zone) {
    this.zone = Objects.requireNonNull(zone, "zone");
    this.dateTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone);
    this.dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(zone);
  }

  /**
   * Formatea un instante con fecha y hora en la zona del writer.
   *
   * @param instant instante
   * @return texto {@code yyyy-MM-dd HH:mm}
   */
  public String formatDateTime(Instant instant) {
    return dateTimeFormat.format(instant);
  }

  /**
   * Describe el rango del reporte.
   *
   * @param range rango, posiblemente {@code null}
   * @return {@value #WHOLE_PERIOD} si no hay límites, o el texto con los extremos presentes
   */
  public String describeRange(DateRange range) {
    if (range == null || range.from() == null && range.to() == null) {
      return WHOLE_PERIOD;
    }
    if (range.from() == null) {
      return "Hasta " + dateFormat.format(range.to());
    }
    if (range.to() == null) {
      return "Desde " + dateFormat.format(range.from());
    }
    return dateFormat.format(range.from()) + " a " + dateFormat.format(range.to());
  }

  /**
   * Zona horaria usada para las fechas.
   *
   * @return zona
   */
  public ZoneId zone() {
    return zone;
  }

  /**
   * Genera el archivo XLSX.
   *
   * @param data datos del reporte
   * @return bytes del libro
   */
  public byte[] write(ReportData data) {
    Objects.requireNonNull(data, "data");
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      CellStyle bold = wb.createCellStyle();
      Font font = wb.createFont();
      font.setBold(true);
      bold.setFont(font);
      writeSummary(wb.createSheet(SUMMARY_SHEET), data, bold);
      writeDetail(wb.createSheet(DETAIL_SHEET), data, bold);
      wb.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException("No se pudo generar el XLSX", e);
    }
  }

  private void writeSummary(Sheet sheet, ReportData data, CellStyle bold) {
    String[][] header = {
      {"Grupo", data.groupName()},
      {"Materia", data.subject()},
      {"Periodo", data.period()},
      {"Rango", describeRange(data.range())},
      {"Generado", formatDateTime(data.generatedAt())}
    };
    for (int i = 0; i < header.length; i++) {
      Row row = sheet.createRow(i);
      row.createCell(0).setCellValue(header[i][0]);
      row.getCell(0).setCellStyle(bold);
      row.createCell(1).setCellValue(header[i][1]);
    }
    Row titles = sheet.createRow(SUMMARY_TABLE_HEADER_ROW);
    for (int c = 0; c < SUMMARY_COLUMNS.size(); c++) {
      titles.createCell(c).setCellValue(SUMMARY_COLUMNS.get(c));
      titles.getCell(c).setCellStyle(bold);
    }
    int r = SUMMARY_TABLE_HEADER_ROW + 1;
    for (StudentAttendance s : data.summary().students()) {
      Row row = sheet.createRow(r++);
      row.createCell(0).setCellValue(s.matricula());
      row.createCell(1).setCellValue(s.name());
      row.createCell(2).setCellValue(s.present());
      row.createCell(3).setCellValue(s.late());
      row.createCell(4).setCellValue(s.absent());
      row.createCell(5).setCellValue(s.excused());
      row.createCell(6).setCellValue(s.applicableSessions());
      if (s.percentage() != null) {
        row.createCell(7).setCellValue(s.percentage());
      }
    }
    Row group = sheet.createRow(r);
    group.createCell(0).setCellValue(GROUP_ROW_LABEL);
    group.getCell(0).setCellStyle(bold);
    if (data.summary().groupPercentage() != null) {
      group.createCell(7).setCellValue(data.summary().groupPercentage());
    }
    sheet.setColumnWidth(0, ID_WIDTH * CHAR_WIDTH);
    sheet.setColumnWidth(1, NAME_WIDTH * CHAR_WIDTH);
    for (int c = 2; c < SUMMARY_COLUMNS.size(); c++) {
      sheet.setColumnWidth(c, NUMBER_WIDTH * CHAR_WIDTH);
    }
  }

  private void writeDetail(Sheet sheet, ReportData data, CellStyle bold) {
    List<ClassSession> sessions = data.summary().sessions();
    Row titles = sheet.createRow(0);
    titles.createCell(0).setCellValue(SUMMARY_COLUMNS.get(0));
    titles.createCell(1).setCellValue(SUMMARY_COLUMNS.get(1));
    for (int i = 0; i < sessions.size(); i++) {
      titles.createCell(i + 2).setCellValue(formatDateTime(sessions.get(i).startedAt()));
    }
    for (int c = 0; c < sessions.size() + 2; c++) {
      titles.getCell(c).setCellStyle(bold);
    }
    int r = 1;
    for (StudentAttendance s : data.summary().students()) {
      Row row = sheet.createRow(r++);
      row.createCell(0).setCellValue(s.matricula());
      row.createCell(1).setCellValue(s.name());
      for (int i = 0; i < sessions.size(); i++) {
        AttendanceStatus st = s.statusBySession().get(sessions.get(i).id());
        if (st != null) {
          row.createCell(i + 2).setCellValue(st.label());
        }
      }
    }
    sheet.setColumnWidth(0, ID_WIDTH * CHAR_WIDTH);
    sheet.setColumnWidth(1, NAME_WIDTH * CHAR_WIDTH);
    for (int i = 0; i < sessions.size(); i++) {
      sheet.setColumnWidth(i + 2, SESSION_WIDTH * CHAR_WIDTH);
    }
  }
}
