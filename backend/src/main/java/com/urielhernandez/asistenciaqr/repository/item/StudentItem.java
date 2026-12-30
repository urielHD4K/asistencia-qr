package com.urielhernandez.asistenciaqr.repository.item;

import com.urielhernandez.asistenciaqr.domain.Student;
import com.urielhernandez.asistenciaqr.repository.Keys;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Ítem {@code STUDENT#matricula / PROFILE}. */
@DynamoDbBean
public class StudentItem extends BaseItem {

  private String matricula;
  private String name;
  private String email;
  private Boolean anonymized;

  /**
   * Construye el ítem a partir del dominio.
   *
   * @param student alumno
   * @return ítem con sus claves
   */
  public static StudentItem from(Student student) {
    StudentItem item = new StudentItem();
    item.setPk(Keys.student(student.matricula()));
    item.setSk(Keys.PROFILE);
    item.setMatricula(student.matricula());
    item.setName(student.name());
    item.setEmail(student.email());
    item.setAnonymized(student.anonymized());
    return item;
  }

  /**
   * Convierte el ítem a dominio.
   *
   * @return alumno
   */
  public Student toDomain() {
    return new Student(matricula, name, email, Boolean.TRUE.equals(anonymized));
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

  public Boolean getAnonymized() {
    return anonymized;
  }

  public void setAnonymized(Boolean anonymized) {
    this.anonymized = anonymized;
  }
}
