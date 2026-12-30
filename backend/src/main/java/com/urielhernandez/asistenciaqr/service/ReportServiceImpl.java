package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.domain.ReportFormat;
import com.urielhernandez.asistenciaqr.repository.FileStorageRepository;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import com.urielhernandez.asistenciaqr.util.PdfReportWriter;
import com.urielhernandez.asistenciaqr.util.XlsxReportWriter;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Implementación de {@link ReportService}. Los datos salen de {@link
 * DashboardService#loadReportData} para que reporte y dashboard coincidan.
 */
@Service
public class ReportServiceImpl implements ReportService {

  /** Vigencia de la URL de descarga. */
  static final Duration URL_TTL = Duration.ofMinutes(15);

  private final DashboardService dashboardService;
  private final FileStorageRepository files;
  private final IdGenerator ids;
  private final Clock clock;
  private final PdfReportWriter pdfWriter;
  private final XlsxReportWriter xlsxWriter;

  /**
   * Crea el servicio con los generadores por defecto.
   *
   * @param dashboardService fuente de los datos del reporte
   * @param files almacenamiento de archivos
   * @param ids generador de ULID
   * @param clock reloj
   */
  @Autowired
  public ReportServiceImpl(
      DashboardService dashboardService,
      FileStorageRepository files,
      IdGenerator ids,
      Clock clock) {
    this(dashboardService, files, ids, clock, new PdfReportWriter(), new XlsxReportWriter());
  }

  ReportServiceImpl(
      DashboardService dashboardService,
      FileStorageRepository files,
      IdGenerator ids,
      Clock clock,
      PdfReportWriter pdfWriter,
      XlsxReportWriter xlsxWriter) {
    this.dashboardService = dashboardService;
    this.files = files;
    this.ids = ids;
    this.clock = clock;
    this.pdfWriter = pdfWriter;
    this.xlsxWriter = xlsxWriter;
  }

  @Override
  public ReportTicket generate(
      String teacherId, String groupId, ReportFormat format, DateRange range) {
    ReportData data = dashboardService.loadReportData(teacherId, groupId, range);
    byte[] content = format == ReportFormat.PDF ? pdfWriter.write(data) : xlsxWriter.write(data);
    String key = "reports/" + teacherId + "/" + ids.newId() + "." + format.extension();
    String fileName = fileName(data.groupName(), format);
    files.put(key, content, format.contentType(), "attachment; filename=\"" + fileName + "\"");
    Instant expiresAt = clock.instant().plus(URL_TTL);
    return new ReportTicket(files.presignedGet(key, URL_TTL).toString(), expiresAt, fileName);
  }

  private String fileName(String groupName, ReportFormat format) {
    LocalDate today = LocalDate.ofInstant(clock.instant(), xlsxWriter.zone());
    return "asistencia-" + slug(groupName) + "-" + today + "." + format.extension();
  }

  /**
   * Normaliza un nombre para usarlo en un archivo: sin acentos, minúsculas y guiones.
   *
   * @param name nombre original
   * @return slug ASCII, o {@code grupo} si queda vacío
   */
  static String slug(String name) {
    String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    String slug =
        ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    return slug.isEmpty() ? "grupo" : slug;
  }
}
