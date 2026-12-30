package com.urielhernandez.asistenciaqr.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.exception.ConflictException;
import com.urielhernandez.asistenciaqr.exception.DeviceAlreadyUsedException;
import com.urielhernandez.asistenciaqr.repository.item.DeviceLockItem;
import com.urielhernandez.asistenciaqr.support.DynamoDbIntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class AttendanceRepositoryIntegrationTest extends DynamoDbIntegrationTest {

  private static final String GID = "01GROUP";
  private static final Instant START = Instant.parse("2026-01-10T15:00:00Z");
  private static final Instant ENDS = START.plusSeconds(600);
  private static final UUID DEVICE = UUID.fromString("3f2b8c1e-9a4d-4e6f-8b7a-1c2d3e4f5a6b");

  private AttendanceRepository repository;

  @BeforeEach
  void setUp() {
    repository = attendanceRepository();
  }

  @Test
  void registersAttendance() {
    AttendanceRecord rec = record("S1", "A0001", START);
    repository.register(rec, DEVICE, ENDS);

    assertThat(repository.find("S1", "A0001")).contains(rec);
    assertThat(repository.findBySession("S1")).containsExactly(rec);
    assertThat(repository.countBySession("S1")).isEqualTo(1);
    assertThat(repository.findByStudent("A0001")).containsExactly(rec);
  }

  @Test
  void sameMatriculaTwiceIsConflict() {
    repository.register(record("S1", "A0001", START), DEVICE, ENDS);

    assertThatThrownBy(
            () -> repository.register(record("S1", "A0001", START), UUID.randomUUID(), ENDS))
        .isInstanceOf(ConflictException.class);
    assertThatThrownBy(() -> repository.register(record("S1", "A0001", START), DEVICE, ENDS))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void sameDeviceWithOtherMatriculaIsDeviceAlreadyUsed() {
    repository.register(record("S1", "A0001", START), DEVICE, ENDS);

    assertThatThrownBy(() -> repository.register(record("S1", "B0002", START), DEVICE, ENDS))
        .isInstanceOf(DeviceAlreadyUsedException.class);
    assertThat(repository.find("S1", "B0002")).isEmpty();
    assertThat(repository.countBySession("S1")).isEqualTo(1);
  }

  @Test
  void sameDeviceInOtherSessionIsAllowed() {
    repository.register(record("S1", "A0001", START), DEVICE, ENDS);
    repository.register(record("S2", "B0002", START.plusSeconds(3600)), DEVICE, ENDS);

    assertThat(repository.countBySession("S2")).isEqualTo(1);
  }

  @Test
  void deviceLockStoresOnlyHashAndTtl() {
    repository.register(record("S1", "A0001", START), DEVICE, ENDS);

    List<Map<String, AttributeValue>> items = scanAll();
    assertThat(items.toString())
        .doesNotContain(DEVICE.toString())
        .doesNotContain(DEVICE.toString().toUpperCase());
    Map<String, AttributeValue> lock =
        items.stream()
            .filter(i -> i.get("SK").s().startsWith(Keys.DEVICE))
            .findFirst()
            .orElseThrow();
    assertThat(lock.get("SK").s()).isEqualTo(Keys.device(DeviceLockItem.hash(DEVICE)));
    assertThat(lock.get("expiresAt").n())
        .isEqualTo(String.valueOf(ENDS.plusSeconds(86_400).getEpochSecond()));
    assertThat(lock.get("matricula").s()).isEqualTo("A0001");
  }

  @Test
  void findsGroupRecordsInRange() {
    AttendanceRecord before = record("S0", "A0001", START.minusSeconds(86_400));
    AttendanceRecord inside = record("S1", "A0001", START);
    AttendanceRecord after = record("S2", "A0001", START.plusSeconds(2 * 86_400));
    repository.register(before, UUID.randomUUID(), ENDS);
    repository.register(inside, UUID.randomUUID(), ENDS);
    repository.register(after, UUID.randomUUID(), ENDS);

    assertThat(repository.findByGroupInRange(GID, START, START.plusSeconds(3600)))
        .containsExactly(inside);
    assertThat(repository.findByGroupInRange("other", START, START.plusSeconds(3600))).isEmpty();
  }

  @Test
  void updateStatusUpsertsAsManual() {
    AttendanceRecord rec = record("S1", "A0001", START);
    repository.register(rec, DEVICE, ENDS);
    Instant now = START.plusSeconds(7200);

    repository.updateStatus("S1", GID, START, "A0001", AttendanceStatus.EXCUSED, now);
    repository.updateStatus("S1", GID, START, "B0002", AttendanceStatus.ABSENT, now);

    assertThat(repository.find("S1", "A0001").orElseThrow())
        .isEqualTo(
            new AttendanceRecord(
                "S1", GID, "A0001", START, AttendanceStatus.EXCUSED, rec.recordedAt(), true, now));
    assertThat(repository.find("S1", "B0002").orElseThrow().recordedAt()).isEqualTo(now);
  }

  private static AttendanceRecord record(String sid, String matricula, Instant startedAt) {
    return new AttendanceRecord(
        sid,
        GID,
        matricula,
        startedAt,
        AttendanceStatus.PRESENT,
        startedAt.plusSeconds(30),
        false,
        null);
  }
}
