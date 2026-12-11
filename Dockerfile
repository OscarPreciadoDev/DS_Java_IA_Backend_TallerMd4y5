# Etapa 1: Compilacion con Maven y Java 17
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .

RUN mvn dependency:go-offline -B

COPY src ./src

RUN mvn clean package -DskipTests -B

# Etapa 2: Ejecucion con Java 17
FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=build /app/target/sillon-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]