package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.ReportFormat;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.FileStorageRepository;
import com.urielhernandez.asistenciaqr.service.ReportService.ReportTicket;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import com.urielhernandez.asistenciaqr.util.PdfReportWriter;
import com.urielhernandez.asistenciaqr.util.XlsxReportWriter;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReportServiceImplTest {

  private static final String TEACHER = "teacher-1";
  private static final String GID = "01JABCDEFGHJKMNPQRSTVWXYZ0";
  private static final Instant NOW = Instant.parse("2026-03-10T18:00:00Z");

  private final DashboardService dashboard = mock(DashboardService.class);
  private final FileStorageRepository files = mock(FileStorageRepository.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final PdfReportWriter pdf = mock(PdfReportWriter.class);
  private final XlsxReportWriter xlsx = mock(XlsxReportWriter.class);
  private ReportService service;
  private ReportData data;

  @BeforeEach
  void setUp() throws Exception {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    service = new ReportServiceImpl(dashboard, files, ids, clock, pdf, xlsx);
    data =
        new ReportData(
            "Redes Ñandú I",
            "Redes",
            "2026-1",
            DateRange.unbounded(),
            NOW,
            new AttendanceSummary(DateRange.unbounded(), List.of(), List.of(), null));
    when(dashboard.loadReportData(TEACHER, GID, DateRange.unbounded())).thenReturn(data);
    when(ids.newId()).thenReturn("01REPORT0000000000000000000");
    when(xlsx.zone()).thenReturn(XlsxReportWriter.DEFAULT_ZONE);
    when(files.presignedGet(anyString(), eq(ReportServiceImpl.URL_TTL)))
        .thenReturn(URI.create("http://s3/report").toURL());
  }

  @Test
  void xlsxUsesXlsxWriterAndReportsPrefix() {
    when(xlsx.write(data)).thenReturn(new byte[] {1});

    ReportTicket ticket = service.generate(TEACHER, GID, ReportFormat.XLSX, DateRange.unbounded());

    String fileName = "asistencia-redes-nandu-i-2026-03-10.xlsx";
    verify(files)
        .put(
            "reports/teacher-1/01REPORT0000000000000000000.xlsx",
            new byte[] {1},
            ReportFormat.XLSX.contentType(),
            "attachment; filename=\"" + fileName + "\"");
    verify(pdf, never()).write(any());
    assertThat(ticket.url()).isEqualTo("http://s3/report");
    assertThat(ticket.fileName()).isEqualTo(fileName);
    assertThat(ticket.expiresAt()).isEqualTo(NOW.plus(ReportServiceImpl.URL_TTL));
  }

  @Test
  void pdfUsesPdfWriter() {
    when(pdf.write(data)).thenReturn(new byte[] {2});

    service.generate(TEACHER, GID, ReportFormat.PDF, DateRange.unbounded());

    ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
    verify(files).put(key.capture(), any(), eq("application/pdf"), anyString());
    assertThat(key.getValue()).startsWith("reports/teacher-1/").endsWith(".pdf");
    verify(xlsx, never()).write(any());
  }

  @Test
  void foreignGroupPropagatesNotFound() {
    when(dashboard.loadReportData(TEACHER, GID, DateRange.unbounded()))
        .thenThrow(new ResourceNotFoundException("Grupo no encontrado"));

    assertThatThrownBy(
            () -> service.generate(TEACHER, GID, ReportFormat.PDF, DateRange.unbounded()))
        .isInstanceOf(ResourceNotFoundException.class);
    verifyNoInteractions(files);
  }

  @Test
  void slugFallsBackWhenEmpty() {
    assertThat(ReportServiceImpl.slug("¡¿!")).isEqualTo("grupo");
    assertThat(ReportServiceImpl.slug("  Cálculo  II ")).isEqualTo("calculo-ii");
  }
}
