# Etapa 1: compilar. Aquí sí hay Maven y el JDK; la imagen final no los lleva.
FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Sin unzip, mvnw baja un .tar.gz y el checksum del .zip falla.
RUN apt-get update -qq && apt-get install -y -qq --no-install-recommends unzip >/dev/null && rm -rf /var/lib/apt/lists/*
RUN chmod +x mvnw && ./mvnw -q dependency:go-offline
COPY src src
# Los tests los corre el CI; aquí solo se empaqueta el jar.
RUN ./mvnw -q -DskipTests package && cp target/flotas-lite-*.jar app.jar

# Etapa 2: ejecutar. Solo el JRE y el jar, sin usuario administrador.
FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a
# La imagen no trae curl y el HEALTHCHECK lo usa.
RUN apt-get update -qq && apt-get install -y -qq --no-install-recommends curl >/dev/null && rm -rf /var/lib/apt/lists/*
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /app/app.jar app.jar
USER app
# 8081 es salud y métricas: no publicarlo en internet.
EXPOSE 8080 8081
# Incluye la conexión a la base.
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
  CMD curl -fsS http://localhost:8081/actuator/health >/dev/null || exit 1
# JAVA_OPTS permite ajustar la memoria sin reconstruir la imagen, por ejemplo -Xmx512m.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
