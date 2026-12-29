FROM eclipse-temurin:25-jdk AS build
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
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
