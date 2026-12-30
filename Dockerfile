# Tek imaj: web/ derlenir, sayfaları backend/ sunar
FROM node:24-slim AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY backend/.mvn/ .mvn/
COPY backend/mvnw backend/pom.xml ./
RUN sh mvnw -B -q dependency:go-offline
COPY backend/src/ src/
COPY --from=web /web/dist/ src/main/resources/static/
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
