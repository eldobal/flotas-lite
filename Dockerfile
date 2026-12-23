# Etapa 1: compilar. Aquí sí hay Maven y el JDK; la imagen final no los lleva.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -q dependency:go-offline
COPY src src
# Los tests los corre el CI; aquí solo se empaqueta el jar.
RUN ./mvnw -q -DskipTests package && cp target/flotas-lite-*.jar app.jar

# Etapa 2: ejecutar. Solo el JRE y el jar, sin usuario administrador.
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /app/app.jar app.jar
USER app
EXPOSE 8080
# Swagger es público: si responde, la app está arriba.
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
  CMD curl -fsS http://localhost:8080/v3/api-docs >/dev/null || exit 1
# JAVA_OPTS permite ajustar la memoria sin reconstruir la imagen, por ejemplo -Xmx512m.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
