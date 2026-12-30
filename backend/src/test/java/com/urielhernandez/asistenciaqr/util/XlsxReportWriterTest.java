package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.StudentAttendance;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class XlsxReportWriterTest {

  private final XlsxReportWriter writer = new XlsxReportWriter();

  @Test
  void describesRangeVariants() {
    Instant a = Instant.parse("2026-02-01T12:00:00Z");
    Instant b = Instant.parse("2026-03-01T12:00:00Z");
    assertThat(writer.describeRange(null)).isEqualTo("Todo el periodo");
    assertThat(writer.describeRange(DateRange.unbounded())).isEqualTo("Todo el periodo");
    assertThat(writer.describeRange(new DateRange(a, null))).isEqualTo("Desde 2026-02-01");
    assertThat(writer.describeRange(new DateRange(null, b))).isEqualTo("Hasta 2026-03-01");
    assertThat(writer.describeRange(new DateRange(a, b))).isEqualTo("2026-02-01 a 2026-03-01");
  }

  @Test
  void formatsInMexicoCityByDefaultAndHonorsCustomZone() {
    Instant t = Instant.parse("2026-02-01T15:30:00Z");
    assertThat(writer.zone().getId()).isEqualTo("America/Mexico_City");
    assertThat(writer.formatDateTime(t)).isEqualTo("2026-02-01 09:30");
    assertThat(new XlsxReportWriter(ZoneOffset.UTC).formatDateTime(t))
        .isEqualTo("2026-02-01 15:30");
  }

  @Test
  void leavesEmptyCellsForNullPercentagesAndNonApplicableSessions() throws IOException {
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
    StudentAttendance late =
        new StudentAttendance("A0001", "Ana", null, 0, 0, 0, 0, 0, null, Map.of());
    StudentAttendance ok =
        new StudentAttendance(
            "B0002", "Beto", null, 1, 0, 0, 0, 1, 100.0, Map.of("S1", AttendanceStatus.PRESENT));
    AttendanceSummary summary =
        new AttendanceSummary(DateRange.unbounded(), List.of(s1), List.of(late, ok), 100.0);
    byte[] bytes =
        writer.write(
            new ReportData(
                "Grupo", "Mate", "2026-1", null, Instant.parse("2026-02-02T00:00:00Z"), summary));

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
      Sheet res = wb.getSheet("Resumen");
      assertThat(res.getRow(3).getCell(1).getStringCellValue()).isEqualTo("Todo el periodo");
      Row anaRow = res.getRow(XlsxReportWriter.SUMMARY_TABLE_HEADER_ROW + 1);
      assertThat(anaRow.getCell(7)).isNull();
      Row group = res.getRow(XlsxReportWriter.SUMMARY_TABLE_HEADER_ROW + 3);
      assertThat(group.getCell(0).getStringCellValue()).isEqualTo("% del grupo");
      assertThat(group.getCell(7).getNumericCellValue()).isEqualTo(100.0);
      Sheet det = wb.getSheet("Detalle");
      assertThat(det.getRow(0).getCell(2).getStringCellValue()).isEqualTo("2026-02-01 09:00");
      assertThat(det.getRow(1).getCell(2)).isNull();
      assertThat(det.getRow(2).getCell(2).getStringCellValue()).isEqualTo("PRESENTE");
    }
  }
}
