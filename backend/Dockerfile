# Imagen para desarrollo local (perfil local). En AWS el backend corre como Lambda.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q -Plocal dependency:go-offline
COPY src ./src
# El perfil Maven "local" agrega Tomcat y genera el jar ejecutable con clasificador "exec".
RUN mvn -B -q -Plocal package -DskipTests \
    && cp target/asistenciaqr-backend-*-exec.jar /app/app.jar
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 app
COPY --from=build /app/app.jar /app/app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
