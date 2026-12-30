package com.urielhernandez.asistenciaqr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.urielhernandez.asistenciaqr.domain.CsvUpload;
import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.exception.InvalidCsvException;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.CsvUploadRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.FileStorageRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.service.CsvImportService.CsvImportResult;
import com.urielhernandez.asistenciaqr.service.CsvImportService.UploadTicket;
import com.urielhernandez.asistenciaqr.util.IdGenerator;
import java.io.ByteArrayInputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CsvImportServiceImplTest {

  private static final String TEACHER = "t1";
  private static final String GID = "01HZZZZZZZZZZZZZZZZZZZZZZZ";
  private static final String UID = "01HYYYYYYYYYYYYYYYYYYYYYYY";
  private static final String KEY = "csv/" + GID + "/" + UID + ".csv";
  private static final Instant NOW = Instant.parse("2026-01-10T10:00:00Z");

  private final GroupRepository groups = mock(GroupRepository.class);
  private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
  private final CsvUploadRepository uploads = mock(CsvUploadRepository.class);
  private final FileStorageRepository files = mock(FileStorageRepository.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private CsvImportServiceImpl service;

  @BeforeEach
  void setUp() {
    service =
        new CsvImportServiceImpl(
            groups, enrollments, uploads, files, ids, Clock.fixed(NOW, ZoneOffset.UTC));
    when(groups.findById(TEACHER, GID))
        .thenReturn(Optional.of(new Group(GID, TEACHER, "Grupo", "Mat", "2026-1", NOW)));
    when(uploads.find(GID, UID))
        .thenReturn(Optional.of(new CsvUpload(GID, UID, KEY, NOW.plusSeconds(3600))));
  }

  private void givenFile(String content) {
    byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
    when(files.head(KEY)).thenReturn(OptionalLong.of(bytes.length));
    when(files.open(KEY)).thenReturn(new ByteArrayInputStream(bytes));
  }

  private void verifyCleanup() {
    verify(files).delete(KEY);
    verify(uploads).delete(GID, UID);
  }

  @Test
  void requestUploadSavesItemAndReturnsPresignedUrl() throws Exception {
    when(ids.newId()).thenReturn(UID);
    when(files.presignedPut(KEY, "text/csv", CsvImportServiceImpl.URL_TTL))
        .thenReturn(new URL("https://s3.example/put"));

    UploadTicket ticket = service.requestUpload(TEACHER, GID);

    assertThat(ticket)
        .isEqualTo(new UploadTicket(UID, "https://s3.example/put", NOW.plusSeconds(300)));
    verify(uploads).save(new CsvUpload(GID, UID, KEY, NOW.plusSeconds(3600)));
  }

  @Test
  void requestUploadForForeignGroupIsNotFound() {
    assertThatThrownBy(() -> service.requestUpload("other", GID))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(uploads, never()).save(any());
  }

  @Test
  void processEnrollsAcceptedAndReportsRejected() {
    // Reloj con milisegundos: enrolledAt debe truncarse a segundos (igual que startedAt).
    service =
        new CsvImportServiceImpl(
            groups,
            enrollments,
            uploads,
            files,
            ids,
            Clock.fixed(NOW.plusMillis(450), ZoneOffset.UTC));
    when(enrollments.findByGroup(GID))
        .thenReturn(List.of(new Enrollment(GID, "A0001", "Ya", null, NOW)));
    givenFile(
        "matricula,nombre,correo\nA0001,Ya Inscrito,a@x.mx\n"
            + "b0002,Ana Peña,ana@x.mx\nx,Malo,m@x.mx\n");

    CsvImportResult result = service.process(TEACHER, GID, UID);

    assertThat(result.enrolled()).isEqualTo(1);
    assertThat(result.rejected()).isEqualTo(2);
    assertThat(result.rejectedRows())
        .extracting(CsvImportService.RejectedRow::line)
        .containsExactly(2, 4);
    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<Enrollment>> captor = ArgumentCaptor.forClass(List.class);
    List<Student> expected = List.of(new Student("B0002", "Ana Peña", "ana@x.mx", false));
    verify(enrollments).enrollAll(eq(expected), captor.capture());
    assertThat(captor.getValue())
        .containsExactly(new Enrollment(GID, "B0002", "Ana Peña", "ana@x.mx", NOW));
    verifyCleanup();
  }

  @Test
  void invalidHeaderDoesNotEnrollAndCleansUp() {
    givenFile("id,nombre,correo\nA0001,Ana,a@x.mx\n");

    assertThatThrownBy(() -> service.process(TEACHER, GID, UID))
        .isInstanceOf(InvalidCsvException.class);
    verify(enrollments, never()).enrollAll(anyList(), anyList());
    verifyCleanup();
  }

  @Test
  void tooManyRowsDoesNotEnrollAndCleansUp() {
    StringBuilder csv = new StringBuilder("matricula,nombre,correo\n");
    for (int i = 0; i < 501; i++) {
      csv.append(String.format("A%05d,Alumno Uno,a%d@x.mx%n", i, i));
    }
    givenFile(csv.toString());

    assertThatThrownBy(() -> service.process(TEACHER, GID, UID))
        .isInstanceOf(InvalidCsvException.class);
    verify(enrollments, never()).enrollAll(anyList(), anyList());
    verifyCleanup();
  }

  @Test
  void fileOverOneMegabyteIsRejectedWithoutReading() {
    when(files.head(KEY)).thenReturn(OptionalLong.of(CsvImportServiceImpl.MAX_BYTES + 1));

    assertThatThrownBy(() -> service.process(TEACHER, GID, UID))
        .isInstanceOf(InvalidCsvException.class);
    verify(files, never()).open(any());
    verifyCleanup();
  }

  @Test
  void missingObjectIsNotFoundAndCleansUp() {
    when(files.head(KEY)).thenReturn(OptionalLong.empty());

    assertThatThrownBy(() -> service.process(TEACHER, GID, UID))
        .isInstanceOf(ResourceNotFoundException.class);
    verifyCleanup();
  }

  @Test
  void unknownUploadIsNotFound() {
    assertThatThrownBy(() -> service.process(TEACHER, GID, "otro"))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(files, never()).delete(any());
  }
}
