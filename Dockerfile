# Backend image for Render (build context = repo root, so /data is available to the Maven build).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY backend/.mvn backend/.mvn
COPY backend/mvnw backend/pom.xml backend/
WORKDIR /src/backend
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
WORKDIR /src
COPY backend/src backend/src
COPY data data
WORKDIR /src/backend
RUN ./mvnw -q -B -DskipTests package && cp target/zdravje-*.jar /app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app.jar app.jar
RUN mkdir -p /app/uploads
ENV UPLOAD_DIR=/app/uploads \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8080
CMD ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
