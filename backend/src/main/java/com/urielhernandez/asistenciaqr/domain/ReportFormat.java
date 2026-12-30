package com.urielhernandez.asistenciaqr.domain;

/** Formato de un reporte de asistencia (requisito 9). */
public enum ReportFormat {
  /** Documento PDF. */
  PDF("pdf", "application/pdf"),
  /** Libro de Excel. */
  XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

  private final String extension;
  private final String contentType;

  ReportFormat(String extension, String contentType) {
    this.extension = extension;
    this.contentType = contentType;
  }

  /** Extensión del archivo sin punto. */
  public String extension() {
    return extension;
  }

  /** Tipo MIME del archivo. */
  public String contentType() {
    return contentType;
  }
}
