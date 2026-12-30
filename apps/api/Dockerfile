# O jar é o mesmo em qualquer processador: compila na arquitetura de quem constrói, sem emulação.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q -B dependency:go-offline
COPY src src
# Os testes rodam no CI, com ./mvnw verify.
RUN ./mvnw -q -B package -DskipTests

FROM eclipse-temurin:25-jre-alpine
# O volume das imagens nasce com o dono desta pasta.
RUN adduser -S -H devquest && mkdir -p /data/assets && chown devquest /data/assets
USER devquest
WORKDIR /app
COPY --from=build /src/target/devquest-api.jar app.jar
EXPOSE 8080
# Metade da memória para os objetos: com mais, um contêiner de 512 MB passa do limite e é encerrado sob carga.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
