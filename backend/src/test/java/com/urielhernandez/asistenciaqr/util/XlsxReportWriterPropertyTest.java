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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Property 16: Round trip del reporte XLSX.
 *
 * <p><b>Validates: Requirements 9.2, 9.3</b>
 */
class XlsxReportWriterPropertyTest {

  private static final Instant BASE = Instant.parse("2026-01-12T14:00:00Z");
  private final XlsxReportWriter writer = new XlsxReportWriter();

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 16: Round trip del reporte XLSX")
  void roundTrip(@ForAll("reports") ReportData data) throws IOException {
    AttendanceSummary summary = data.summary();
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(writer.write(data)))) {
      Sheet res = wb.getSheet(XlsxReportWriter.SUMMARY_SHEET);
      assertThat(text(res.getRow(0).getCell(1))).isEqualTo(data.groupName());
      assertThat(text(res.getRow(1).getCell(1))).isEqualTo(data.subject());
      assertThat(text(res.getRow(2).getCell(1))).isEqualTo(data.period());
      assertThat(text(res.getRow(3).getCell(1))).isEqualTo(writer.describeRange(data.range()));
      assertThat(text(res.getRow(4).getCell(1)))
          .isEqualTo(writer.formatDateTime(data.generatedAt()));

      List<StudentAttendance> students = summary.students();
      int first = XlsxReportWriter.SUMMARY_TABLE_HEADER_ROW + 1;
      for (int i = 0; i < students.size(); i++) {
        StudentAttendance s = students.get(i);
        Row row = res.getRow(first + i);
        assertThat(text(row.getCell(0))).isEqualTo(s.matricula());
        assertThat(text(row.getCell(1))).isEqualTo(s.name());
        assertThat(num(row.getCell(2))).isEqualTo(s.present());
        assertThat(num(row.getCell(3))).isEqualTo(s.late());
        assertThat(num(row.getCell(4))).isEqualTo(s.absent());
        assertThat(num(row.getCell(5))).isEqualTo(s.excused());
        assertThat(num(row.getCell(6))).isEqualTo(s.applicableSessions());
        assertThat(pct(row.getCell(7))).isEqualTo(s.percentage());
      }
      Row group = res.getRow(first + students.size());
      assertThat(text(group.getCell(0))).isEqualTo(XlsxReportWriter.GROUP_ROW_LABEL);
      assertThat(pct(group.getCell(7))).isEqualTo(summary.groupPercentage());
      assertThat(res.getLastRowNum()).isEqualTo(first + students.size());

      Sheet det = wb.getSheet(XlsxReportWriter.DETAIL_SHEET);
      List<ClassSession> sessions = summary.sessions();
      for (int j = 0; j < sessions.size(); j++) {
        assertThat(text(det.getRow(0).getCell(j + 2)))
            .isEqualTo(writer.formatDateTime(sessions.get(j).startedAt()));
      }
      assertThat(det.getPhysicalNumberOfRows()).isEqualTo(students.size() + 1);
      for (int i = 0; i < students.size(); i++) {
        StudentAttendance s = students.get(i);
        Row row = det.getRow(i + 1);
        assertThat(text(row.getCell(0))).isEqualTo(s.matricula());
        for (int j = 0; j < sessions.size(); j++) {
          AttendanceStatus st = s.statusBySession().get(sessions.get(j).id());
          Cell c = row.getCell(j + 2);
          if (st == null) {
            assertThat(c).isNull();
          } else {
            assertThat(AttendanceStatus.fromLabel(text(c))).isEqualTo(st);
          }
        }
      }
    }
  }

  private static String text(Cell c) {
    return c.getStringCellValue();
  }

  private static int num(Cell c) {
    return (int) c.getNumericCellValue();
  }

  private static Double pct(Cell c) {
    return c == null ? null : c.getNumericCellValue();
  }

  @Provide
  Arbitrary<ReportData> reports() {
    Arbitrary<String> names =
        Arbitraries.strings()
            .withChars("abcdefghijklmnñopqrstuvwxyzÁÉÍÓÚáéíóú ,\"'")
            .ofMinLength(1)
            .ofMaxLength(40);
    Arbitrary<Integer> sessionCount = Arbitraries.integers().between(0, 6);
    Arbitrary<List<StudentSeed>> seeds =
        Combinators.combine(
                Arbitraries.strings().alpha().numeric().ofMinLength(4).ofMaxLength(20),
                names,
                Arbitraries.of(AttendanceStatus.class).injectNull(0.2).list().ofSize(6))
            .as(StudentSeed::new)
            .list()
            .ofMaxSize(15);
    Arbitrary<DateRange> ranges =
        Arbitraries.of(
                DateRange.unbounded(),
                new DateRange(BASE, null),
                new DateRange(null, BASE.plusSeconds(86_400L * 30)),
                new DateRange(BASE, BASE.plusSeconds(86_400L * 30)))
            .injectNull(0.2);
    return Combinators.combine(
            names, names, sessionCount, seeds, ranges, Arbitraries.longs().between(0, 10_000_000L))
        .as((g, subj, n, st, range, gen) -> build(g, subj, n, st, range, BASE.plusSeconds(gen)));
  }

  private static ReportData build(
      String group,
      String subject,
      int n,
      List<StudentSeed> seeds,
      DateRange range,
      Instant generated) {
    List<ClassSession> sessions = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      Instant start = BASE.plusSeconds(86_400L * i + 37L * i);
      sessions.add(new ClassSession("S" + i, "G", group, start, 10, 5, start.plusSeconds(600), 0));
    }
    List<StudentAttendance> students = new ArrayList<>();
    double sum = 0;
    int withPct = 0;
    for (StudentSeed seed : seeds) {
      Map<String, AttendanceStatus> detail = new LinkedHashMap<>();
      Map<AttendanceStatus, Integer> totals = new EnumMap<>(AttendanceStatus.class);
      for (int i = 0; i < n; i++) {
        AttendanceStatus st = seed.statuses().get(i);
        if (st != null) {
          detail.put("S" + i, st);
          totals.merge(st, 1, Integer::sum);
        }
      }
      int attended = detail.size() - totals.getOrDefault(AttendanceStatus.ABSENT, 0);
      Double p = detail.isEmpty() ? null : Math.round(attended * 1000.0 / detail.size()) / 10.0;
      if (p != null) {
        sum += p;
        withPct++;
      }
      students.add(
          new StudentAttendance(
              seed.matricula(),
              seed.name(),
              null,
              totals.getOrDefault(AttendanceStatus.PRESENT, 0),
              totals.getOrDefault(AttendanceStatus.LATE, 0),
              totals.getOrDefault(AttendanceStatus.ABSENT, 0),
              totals.getOrDefault(AttendanceStatus.EXCUSED, 0),
              detail.size(),
              p,
              detail));
    }
    Double groupPct = withPct == 0 ? null : Math.round(sum * 10.0 / withPct) / 10.0;
    AttendanceSummary summary =
        new AttendanceSummary(
            range == null ? DateRange.unbounded() : range, sessions, students, groupPct);
    return new ReportData(group, subject, "2026-1", range, generated, summary);
  }

  private record StudentSeed(String matricula, String name, List<AttendanceStatus> statuses) {}
}
