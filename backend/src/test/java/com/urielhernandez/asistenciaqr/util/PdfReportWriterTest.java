package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Pruebas del PDF. Validates: Requirements 9.2. */
class PdfReportWriterTest {

  private final PdfReportWriter writer = new PdfReportWriter();

  private static String text(byte[] pdf) throws IOException {
    try (PdfReader reader = new PdfReader(pdf)) {
      StringBuilder sb = new StringBuilder();
      PdfTextExtractor ex = new PdfTextExtractor(reader);
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        sb.append(ex.getTextFromPage(p)).append('\n');
      }
      return sb.toString();
    }
  }

  @Test
  void writesHeaderRowsAndGroupPercentage() throws IOException {
    ClassSession s1 =
        new ClassSession(
            "S1",
            "G",
            "Grupo",
            Instant.parse("2026-02-01T15:00:00Z"),
            10,
            5,
            Instant.parse("2026-02-01T15:10:00Z"),
            0);
    StudentAttendance nino =
        new StudentAttendance(
            "A0001",
            "José Muñoz Íñiguez",
            null,
            1,
            0,
            0,
            0,
            1,
            100.0,
            Map.of("S1", AttendanceStatus.PRESENT));
    StudentAttendance low =
        new StudentAttendance(
            "B0002", "Beto", null, 0, 0, 1, 0, 1, 0.0, Map.of("S1", AttendanceStatus.ABSENT));
    AttendanceSummary summary =
        new AttendanceSummary(DateRange.unbounded(), List.of(s1), List.of(nino, low), 50.0);
    String t =
        text(
            writer.write(
                new ReportData(
                    "Grupo Ñ",
                    "Matemáticas",
                    "2026-1",
                    new DateRange(Instant.parse("2026-02-01T12:00:00Z"), null),
                    Instant.parse("2026-02-02T15:30:00Z"),
                    summary)));
    assertThat(t)
        .contains("Reporte de asistencia")
        .contains("Grupo: Grupo Ñ")
        .contains("Materia: Matemáticas")
        .contains("Periodo: 2026-1")
        .contains("Rango: Desde 2026-02-01")
        .contains("Generado: 2026-02-02 09:30")
        .contains("Matrícula")
        .contains("% Asistencia")
        .contains("José Muñoz Íñiguez")
        .contains("100.0%")
        .contains("% del grupo")
        .contains("50.0%");
  }

  @Test
  void leavesPercentagesEmptyWithoutSessions() throws IOException {
    StudentAttendance ana =
        new StudentAttendance("A0001", "Ana", null, 0, 0, 0, 0, 0, null, Map.of());
    AttendanceSummary summary =
        new AttendanceSummary(DateRange.unbounded(), List.of(), List.of(ana), null);
    String t =
        text(
            writer.write(
                new ReportData(
                    "G", "M", "2026-1", null, Instant.parse("2026-02-02T00:00:00Z"), summary)));
    assertThat(t).contains("Rango: Todo el periodo").contains("Ana").doesNotContain("%)");
    assertThat(t).doesNotContainPattern("\\d%");
    assertThat(PdfReportWriter.percent(null)).isEmpty();
  }
}
