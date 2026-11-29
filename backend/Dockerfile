# --- 1. aşama: derle (Maven + JDK 21) ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./
COPY src/ src/
RUN mvn -B -q -DskipTests package

# --- 2. aşama: çalıştır (sadece JRE, daha küçük imaj) ---
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/backend-0.0.1-SNAPSHOT.jar app.jar
# Ücretsiz sunucu 512 MB RAM / 0.1 CPU: belleği sınırla, hızlı açılış için basit GC ve JIT
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]