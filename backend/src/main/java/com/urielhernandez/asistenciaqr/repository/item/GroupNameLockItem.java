package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.repository.Keys;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Candado {@code TEACHER#sub / GROUPNAME#periodo#nombre} que impide nombres duplicados. */
@DynamoDbBean
public class GroupNameLockItem extends BaseItem {

  private String gid;

  /**
   * Construye el candado de un grupo.
   *
   * @param group grupo
   * @return candado con sus claves
   */
  public static GroupNameLockItem from(Group group) {
    GroupNameLockItem item = new GroupNameLockItem();
    item.setPk(Keys.teacher(group.teacherId()));
    item.setSk(Keys.groupName(group.period(), group.name()));
    item.setGid(group.id());
    return item;
  }

  public String getGid() {
    return gid;
  }

  public void setGid(String gid) {
    this.gid = gid;
  }
}
