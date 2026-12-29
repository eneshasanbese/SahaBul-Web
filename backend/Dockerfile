FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sh mvnw -B -q dependency:go-offline
COPY src/ src/
RUN sh mvnw -B -q -DskipTests package \
    && java -Djarmode=tools -jar target/backend-*.jar extract --destination /app

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/ ./
RUN mv backend-*.jar backend.jar
# Sınıf arşivi: uygulama bir kez veritabanısız açılıp kapanır, yüklenen sınıflar app.jsa'ya yazılır.
RUN java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
    -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
    -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
    -DDATABASE_URL=jdbc:postgresql://localhost/none -DDATABASE_USERNAME=none -DDATABASE_PASSWORD=none \
    -DFIREBASE_CREDENTIALS_BASE64= \
    -jar backend.jar
USER 1000
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-XX:MaxRAMPercentage=50", "-Xss512k", "-jar", "backend.jar"]
