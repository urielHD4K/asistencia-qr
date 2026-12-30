package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.AttendanceRecord;
import com.urielhernandez.asistenciaqr.domain.AttendanceStatus;
import com.urielhernandez.asistenciaqr.repository.Keys;
import java.time.Instant;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/**
 * Ítem {@code SESSION#sid / STUDENT#matricula}, indexado en GSI1 por alumno ({@code ATT#sid}) y en
 * GSI2 por grupo ({@code startedAt#sid#matricula}).
 */
@DynamoDbBean
public class AttendanceItem extends BaseItem {

  private String sid;
  private String gid;
  private String matricula;
  private Instant sessionStartedAt;
  private String status;
  private Instant recordedAt;
  private boolean manual;
  private Instant updatedAt;

  /**
   * Construye el ítem a partir del dominio.
   *
   * @param attendance registro de asistencia
   * @return ítem con sus claves primarias y de GSI1 y GSI2
   */
  public static AttendanceItem from(AttendanceRecord attendance) {
    AttendanceItem item = new AttendanceItem();
    item.setPk(Keys.session(attendance.sessionId()));
    item.setSk(Keys.student(attendance.matricula()));
    item.setGsi1pk(Keys.student(attendance.matricula()));
    item.setGsi1sk(Keys.attendance(attendance.sessionId()));
    item.setGsi2pk(Keys.group(attendance.groupId()));
    item.setGsi2sk(
        attendance.sessionStartedAt()
            + "#"
            + attendance.sessionId()
            + "#"
            + attendance.matricula());
    item.setSid(attendance.sessionId());
    item.setGid(attendance.groupId());
    item.setMatricula(attendance.matricula());
    item.setSessionStartedAt(attendance.sessionStartedAt());
    item.setStatus(attendance.status().name());
    item.setRecordedAt(attendance.recordedAt());
    item.setManual(attendance.manual());
    item.setUpdatedAt(attendance.updatedAt());
    return item;
  }

  /**
   * Convierte el ítem a dominio.
   *
   * @return registro de asistencia
   */
  public AttendanceRecord toDomain() {
    return new AttendanceRecord(
        sid,
        gid,
        matricula,
        sessionStartedAt,
        AttendanceStatus.valueOf(status),
        recordedAt,
        manual,
        updatedAt);
  }

  public String getSid() {
    return sid;
  }

  public void setSid(String sid) {
    this.sid = sid;
  }

  public String getGid() {
    return gid;
  }

  public void setGid(String gid) {
    this.gid = gid;
  }

  public String getMatricula() {
    return matricula;
  }

  public void setMatricula(String matricula) {
    this.matricula = matricula;
  }

  public Instant getSessionStartedAt() {
    return sessionStartedAt;
  }

  public void setSessionStartedAt(Instant sessionStartedAt) {
    this.sessionStartedAt = sessionStartedAt;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }

  public void setRecordedAt(Instant recordedAt) {
    this.recordedAt = recordedAt;
  }

  public boolean isManual() {
    return manual;
  }

  public void setManual(boolean manual) {
    this.manual = manual;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
