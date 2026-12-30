package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.exception.InvalidCsvException;
import com.urielhernandez.asistenciaqr.repository.CsvUploadRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.FileStorageRepository;
import com.urielhernandez.asistenciaqr.service.CsvImportService.CsvImportResult;
import com.urielhernandez.asistenciaqr.service.CsvImportService.UploadTicket;
import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import com.urielhernandez.asistenciaqr.support.S3IntegrationSupport;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Full CSV import flow against DynamoDB Local and S3Mock. */
class CsvImportServiceIntegrationTest extends DynamoDbIntegrationTest {

  private static final String TEACHER = "teacher-1";

  private final Clock clock = Clock.systemUTC();
  private final IdGenerator ids = new IdGenerator(clock);
  private EnrollmentRepository enrollments;
  private CsvUploadRepository uploads;
  private FileStorageRepository files;
  private CsvImportService service;
  private String gid;
  private String bucket;

  @BeforeEach
  void setUp() {
    enrollments = enrollmentRepository();
    uploads = new CsvUploadRepository(tables);
    bucket = S3IntegrationSupport.newBucket();
    files = S3IntegrationSupport.fileStorage(bucket);
    service = new CsvImportServiceImpl(groupRepository(), enrollments, uploads, files, ids, clock);
    gid = ids.newId();
    groupRepository().create(new Group(gid, TEACHER, "Redes I", "Redes", "2026-1", Instant.now()));
  }

  @Test
  void uploadsProcessesAndDeletesFile() throws Exception {
    UploadTicket ticket = service.requestUpload(TEACHER, gid);
    put(
        ticket.url(),
        "matricula,nombre,correo\n"
            + "a0001,\"Peña, Ana\",ana@x.mx\n"
            + "B0002,José Núñez,jose@x.mx\n"
            + "bad!,Juan,juan@x.mx\n"
            + "A0001,Ana otra vez,ana2@x.mx\n");

    CsvImportResult result = service.process(TEACHER, gid, ticket.uploadId());

    assertThat(result.enrolled()).as(result.toString()).isEqualTo(2);
    assertThat(result.rejected()).isEqualTo(2);
    assertThat(result.rejectedRows()).extracting(r -> r.line()).containsExactly(4, 5);
    List<Enrollment> stored = enrollments.findByGroup(gid);
    assertThat(stored)
        .extracting(Enrollment::matricula, Enrollment::name)
        .containsExactlyInAnyOrder(tuple("A0001", "Peña, Ana"), tuple("B0002", "José Núñez"));
    assertNoObjects();
    assertThat(uploads.find(gid, ticket.uploadId())).isEmpty();
  }

  @Test
  void invalidHeaderEnrollsNothingAndDeletesFile() throws Exception {
    UploadTicket ticket = service.requestUpload(TEACHER, gid);
    put(ticket.url(), "id,name,mail\nA0001,Ana,\n");

    assertThatThrownBy(() -> service.process(TEACHER, gid, ticket.uploadId()))
        .isInstanceOf(InvalidCsvException.class);

    assertThat(enrollments.findByGroup(gid)).isEmpty();
    assertNoObjects();
  }

  private void assertNoObjects() {
    assertThat(S3IntegrationSupport.S3.listObjectsV2(r -> r.bucket(bucket)).contents()).isEmpty();
  }

  private static void put(String url, String body) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "text/csv")
            .PUT(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .build();
    HttpResponse<String> response =
        HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }
}
