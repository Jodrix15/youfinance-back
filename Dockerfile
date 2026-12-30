# Paso 1: compilar con Maven y Java 21
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -B clean package -DskipTests

# Paso 2: ejecutar con una imagen ligera, sin Maven ni código fuente
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar

# Un usuario sin privilegios: si alguien entrara en la app, no sería root
RUN useradd --system --no-create-home finanzas
USER finanzas

# Para no superar los 512 MB de RAM de Render
ENV JAVA_OPTS="-XX:+UseSerialGC -Xss512k -XX:MaxRAMPercentage=70.0"

EXPOSE 8080

# exec: Java recibe la señal de parada de Render y cierra bien
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
