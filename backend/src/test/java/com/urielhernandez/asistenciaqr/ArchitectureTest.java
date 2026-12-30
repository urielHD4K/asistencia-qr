package com.urielhernandez.asistenciaqr;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Reglas de capas del backend (requisito 16.2). */
@AnalyzeClasses(
    packages = "com.urielhernandez.asistenciaqr",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  private static final String BASE = "com.urielhernandez.asistenciaqr";

  @ArchTest
  static final ArchRule controllersOnlyDependOnServicesAndDtos =
      classes()
          .that()
          .resideInAPackage(BASE + ".controller..")
          .should()
          .onlyDependOnClassesThat()
          .resideInAnyPackage(
              BASE + ".controller..",
              BASE + ".service..",
              BASE + ".dto..",
              BASE + ".mapper..",
              BASE + ".domain..",
              BASE + ".exception..",
              "java..",
              "jakarta.validation..",
              "org.springframework.web..",
              "org.springframework.http..",
              "org.springframework.validation..",
              "org.springframework.stereotype..",
              "org.springframework.beans.factory.annotation..")
          .allowEmptyShould(true);

  /**
   * Solo {@code repository} usa el SDK de DynamoDB. Se excluye {@code config} de forma explícita
   * porque {@code DynamoDbConfig} construye los beans {@code DynamoDbClient} y {@code
   * DynamoDbEnhancedClient} que luego se inyectan en los repositorios; no contiene acceso a datos.
   */
  @ArchTest
  static final ArchRule onlyRepositoryUsesDynamoDbSdk =
      noClasses()
          .that()
          .resideOutsideOfPackages(BASE + ".repository..", BASE + ".config..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("software.amazon.awssdk.services.dynamodb..")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule servicesDoNotUseHttpOrServlet =
      noClasses()
          .that()
          .resideInAPackage(BASE + ".service..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("org.springframework.http..", "jakarta.servlet..")
          .allowEmptyShould(true);
}
