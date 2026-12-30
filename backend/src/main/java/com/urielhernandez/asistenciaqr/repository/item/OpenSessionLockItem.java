package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.ClassSession;
import com.urielhernandez.asistenciaqr.repository.Keys;
import java.time.Instant;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/**
 * Candado {@code GROUP#gid / OPEN_SESSION}: garantiza una sola sesión abierta por grupo. {@code
 * endsAt} se guarda en epoch segundos para compararlo en la condición de escritura.
 */
@DynamoDbBean
public class OpenSessionLockItem extends BaseItem {

  private String sid;
  private Instant startedAt;
  private Long endsAt;

  /**
   * Construye el candado de la sesión.
   *
   * @param session sesión que se abre
   * @return ítem con sus claves
   */
  public static OpenSessionLockItem from(ClassSession session) {
    OpenSessionLockItem item = new OpenSessionLockItem();
    item.setPk(Keys.group(session.groupId()));
    item.setSk(Keys.OPEN_SESSION);
    item.setSid(session.id());
    item.setStartedAt(session.startedAt());
    item.setEndsAt(session.endsAt().getEpochSecond());
    return item;
  }

  public String getSid() {
    return sid;
  }

  public void setSid(String sid) {
    this.sid = sid;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public void setStartedAt(Instant startedAt) {
    this.startedAt = startedAt;
  }

  public Long getEndsAt() {
    return endsAt;
  }

  public void setEndsAt(Long endsAt) {
    this.endsAt = endsAt;
  }
}
