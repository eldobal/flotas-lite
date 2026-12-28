# Etapa 1: compilar. Aquí sí hay Maven y el JDK; la imagen final no los lleva.
FROM eclipse-temurin:21-jdk@sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d AS build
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
FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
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
