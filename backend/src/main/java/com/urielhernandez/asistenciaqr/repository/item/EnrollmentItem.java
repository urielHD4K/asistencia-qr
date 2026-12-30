package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.Enrollment;
import com.urielhernandez.asistenciaqr.repository.Keys;
import java.time.Instant;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Ítem {@code GROUP#gid / STUDENT#matricula}, indexado en GSI1 por alumno. */
@DynamoDbBean
public class EnrollmentItem extends BaseItem {

  private String gid;
  private String matricula;
  private String name;
  private String email;
  private Instant enrolledAt;

  /**
   * Construye el ítem a partir del dominio.
   *
   * @param enrollment inscripción
   * @return ítem con sus claves primarias y de GSI1
   */
  public static EnrollmentItem from(Enrollment enrollment) {
    EnrollmentItem item = new EnrollmentItem();
    item.setPk(Keys.group(enrollment.groupId()));
    item.setSk(Keys.student(enrollment.matricula()));
    item.setGsi1pk(Keys.student(enrollment.matricula()));
    item.setGsi1sk(Keys.group(enrollment.groupId()));
    item.setGid(enrollment.groupId());
    item.setMatricula(enrollment.matricula());
    item.setName(enrollment.name());
    item.setEmail(enrollment.email());
    item.setEnrolledAt(enrollment.enrolledAt());
    return item;
  }

  /**
   * Convierte el ítem a dominio.
   *
   * @return inscripción
   */
  public Enrollment toDomain() {
    return new Enrollment(gid, matricula, name, email, enrolledAt);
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

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public Instant getEnrolledAt() {
    return enrolledAt;
  }

  public void setEnrolledAt(Instant enrolledAt) {
    this.enrolledAt = enrolledAt;
  }
}
