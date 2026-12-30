package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.repository.Keys;
import java.time.Instant;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Ítem {@code TEACHER#sub / GROUP#gid}. */
@DynamoDbBean
public class GroupItem extends BaseItem {

  private String gid;
  private String name;
  private String subject;
  private String period;
  private Instant createdAt;

  /**
   * Construye el ítem a partir del dominio.
   *
   * @param group grupo
   * @return ítem con sus claves
   */
  public static GroupItem from(Group group) {
    GroupItem item = new GroupItem();
    item.setPk(Keys.teacher(group.teacherId()));
    item.setSk(Keys.group(group.id()));
    item.setGid(group.id());
    item.setName(group.name());
    item.setSubject(group.subject());
    item.setPeriod(group.period());
    item.setCreatedAt(group.createdAt());
    return item;
  }

  /**
   * Convierte el ítem a dominio.
   *
   * @return grupo
   */
  public Group toDomain() {
    String teacherId = getPk().substring(Keys.TEACHER.length());
    return new Group(gid, teacherId, name, subject, period, createdAt);
  }

  public String getGid() {
    return gid;
  }

  public void setGid(String gid) {
    this.gid = gid;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getSubject() {
    return subject;
  }

  public void setSubject(String subject) {
    this.subject = subject;
  }

  public String getPeriod() {
    return period;
  }

  public void setPeriod(String period) {
    this.period = period;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }
}
