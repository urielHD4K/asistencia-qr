package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.repository.Keys;
import java.time.Instant;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Ítem {@code GROUP#gid / SESSION#startedAt#sid}. */
@DynamoDbBean
public class ClassSessionItem extends BaseItem {

  private String sid;
  private String gid;
  private String groupName;
  private Instant startedAt;
  private Integer durationMin;
  private Integer lateMin;
  private Instant closedAt;
  private Integer blockedAttempts;

  /**
   * Construye el ítem a partir del dominio.
   *
   * @param session sesión
   * @return ítem con sus claves
   */
  public static ClassSessionItem from(ClassSession session) {
    ClassSessionItem item = new ClassSessionItem();
    item.setPk(Keys.group(session.groupId()));
    item.setSk(Keys.sessionSort(session.startedAt().toString(), session.id()));
    item.setSid(session.id());
    item.setGid(session.groupId());
    item.setGroupName(session.groupName());
    item.setStartedAt(session.startedAt());
    item.setDurationMin(session.durationMinutes());
    item.setLateMin(session.lateThresholdMinutes());
    item.setClosedAt(session.closedAt());
    item.setBlockedAttempts(session.blockedAttempts());
    return item;
  }

  /**
   * Convierte el ítem a dominio.
   *
   * @return sesión
   */
  public ClassSession toDomain() {
    return new ClassSession(
        sid,
        gid,
        groupName,
        startedAt,
        durationMin == null ? 0 : durationMin,
        lateMin == null ? 0 : lateMin,
        closedAt,
        blockedAttempts == null ? 0 : blockedAttempts);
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

  public String getGroupName() {
    return groupName;
  }

  public void setGroupName(String groupName) {
    this.groupName = groupName;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public void setStartedAt(Instant startedAt) {
    this.startedAt = startedAt;
  }

  public Integer getDurationMin() {
    return durationMin;
  }

  public void setDurationMin(Integer durationMin) {
    this.durationMin = durationMin;
  }

  public Integer getLateMin() {
    return lateMin;
  }

  public void setLateMin(Integer lateMin) {
    this.lateMin = lateMin;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public void setClosedAt(Instant closedAt) {
    this.closedAt = closedAt;
  }

  public Integer getBlockedAttempts() {
    return blockedAttempts;
  }

  public void setBlockedAttempts(Integer blockedAttempts) {
    this.blockedAttempts = blockedAttempts;
  }
}
