package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.CsvUpload;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.InvalidCsvException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.CsvUploadRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.FileStorageRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.CsvStudentParser;
import com.urielhernandez.asistenciaqr.util.CsvStudentParser.CsvParseResult;
import com.urielhernandez.asistenciaqr.util.CsvStudentParser.CsvStudentRow;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Implementación de {@link CsvImportService}. Como una URL PUT prefirmada no limita el tamaño del
 * cuerpo, el archivo se mide con HeadObject y se rechaza si excede {@link #MAX_BYTES}.
 */
@Service
public class CsvImportServiceImpl implements CsvImportService {

  /** Tamaño máximo del CSV. */
  public static final long MAX_BYTES = 1024L * 1024L;

  static final Duration URL_TTL = Duration.ofMinutes(5);
  static final Duration UPLOAD_TTL = Duration.ofHours(1);
  static final String CONTENT_TYPE = "text/csv";

  private final GroupRepository groups;
  private final EnrollmentRepository enrollments;
  private final CsvUploadRepository uploads;
  private final FileStorageRepository files;
  private final IdGenerator ids;
  private final Clock clock;
  private final CsvStudentParser parser = new CsvStudentParser();

  /**
   * Crea el servicio.
   *
   * @param groups repositorio de grupos
   * @param enrollments repositorio de inscripciones
   * @param uploads repositorio de cargas
   * @param files almacenamiento de archivos
   * @param ids generador de ULID
   * @param clock reloj
   */
  public CsvImportServiceImpl(
      GroupRepository groups,
      EnrollmentRepository enrollments,
      CsvUploadRepository uploads,
      FileStorageRepository files,
      IdGenerator ids,
      Clock clock) {
    this.groups = groups;
    this.enrollments = enrollments;
    this.uploads = uploads;
    this.files = files;
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public UploadTicket requestUpload(String teacherId, String groupId) {
    requireGroup(teacherId, groupId);
    String uploadId = ids.newId();
    String key = "csv/" + groupId + "/" + uploadId + ".csv";
    Instant now = clock.instant();
    uploads.save(new CsvUpload(groupId, uploadId, key, now.plus(UPLOAD_TTL)));
    String url = files.presignedPut(key, CONTENT_TYPE, URL_TTL).toString();
    return new UploadTicket(uploadId, url, now.plus(URL_TTL));
  }

  @Override
  public CsvImportResult process(String teacherId, String groupId, String uploadId) {
    requireGroup(teacherId, groupId);
    CsvUpload upload =
        uploads
            .find(groupId, uploadId)
            .orElseThrow(() -> new ResourceNotFoundException("La carga no existe"));
    try {
      OptionalLong size = files.head(upload.s3Key());
      if (size.isEmpty()) {
        throw new ResourceNotFoundException("El archivo no se ha subido");
      }
      if (size.getAsLong() > MAX_BYTES) {
        throw new InvalidCsvException("El archivo excede 1 MB");
      }
      Set<String> enrolled =
          enrollments.findByGroup(groupId).stream()
              .map(Enrollment::matricula)
              .collect(Collectors.toSet());
      CsvParseResult parsed;
      try (InputStream in = files.open(upload.s3Key())) {
        parsed = parser.parse(in, enrolled);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      enroll(groupId, parsed.accepted());
      List<RejectedRow> rejected =
          parsed.rejected().stream().map(r -> new RejectedRow(r.line(), r.reason())).toList();
      return new CsvImportResult(parsed.accepted().size(), rejected.size(), rejected);
    } finally {
      files.delete(upload.s3Key());
      uploads.delete(groupId, uploadId);
    }
  }

  private void enroll(String groupId, List<CsvStudentRow> rows) {
    if (rows.isEmpty()) {
      return;
    }
    // Mismo truncado que ClassSession.startedAt, para que enrolledAt <= startedAt sea exacto.
    Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
    List<Student> students =
        rows.stream().map(r -> new Student(r.matricula(), r.name(), r.email(), false)).toList();
    List<Enrollment> news =
        rows.stream()
            .map(r -> new Enrollment(groupId, r.matricula(), r.name(), r.email(), now))
            .toList();
    enrollments.enrollAll(students, news);
  }

  private void requireGroup(String teacherId, String groupId) {
    if (groups.findById(teacherId, groupId).isEmpty()) {
      throw new ResourceNotFoundException("El grupo no existe");
    }
  }
}
