package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.ReportFormat;
import com.urielhernandez.asistenciaqr.service.ReportService.ReportTicket;
import com.urielhernandez.asistenciaqr.support.S3IntegrationSupport;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** Generates an XLSX report, uploads it to S3Mock and downloads it through the presigned URL. */
class ReportServiceIntegrationTest {

  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";

  @Test
  void uploadsXlsxThatDownloadsWithPresignedUrl() throws Exception {
    Clock clock = Clock.systemUTC();
    DashboardService dashboard = mock(DashboardService.class);
    when(dashboard.loadReportData(TEACHER, GID, DateRange.unbounded()))
        .thenReturn(
            new ReportData(
                "Redes I",
                "Redes",
                "2026-1",
                DateRange.unbounded(),
                Instant.now(),
                new AttendanceSummary(DateRange.unbounded(), List.of(), List.of(), null)));
    ReportService service =
        new ReportServiceImpl(
            dashboard,
            S3IntegrationSupport.fileStorage(S3IntegrationSupport.newBucket()),
            new IdGenerator(clock),
            clock);

    ReportTicket ticket = service.generate(TEACHER, GID, ReportFormat.XLSX, DateRange.unbounded());

    HttpResponse<byte[]> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create(ticket.url())).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.headers().firstValue("Content-Type"))
        .hasValue(ReportFormat.XLSX.contentType());
    assertThat(ticket.fileName()).startsWith("asistencia-redes-i-").endsWith(".xlsx");
    try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.body()))) {
      assertThat(workbook.getNumberOfSheets()).isGreaterThanOrEqualTo(1);
    }
  }
}
