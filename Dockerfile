# Build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# Run
FROM eclipse-temurin:21-jre
WORKDIR /app
# yt-dlp (public domain, https://github.com/yt-dlp/yt-dlp) fetches the picture of TikTok, Instagram and Facebook
# links (doc 38). Its single-file Linux build needs no Python. The latest release on every build: those sites change
# often and a newer yt-dlp follows them, so redeploying updates it.
ADD https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_linux /usr/local/bin/yt-dlp
RUN chmod 755 /usr/local/bin/yt-dlp
RUN useradd --system --uid 1001 subul
COPY --from=build /src/target/subul-backend-*.jar app.jar
USER subul
EXPOSE 8080
# Small instances (512 MB) work with these defaults; add more flags with JAVA_OPTS, no rebuild needed.
ENV JAVA_OPTS=""
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k $JAVA_OPTS -jar /app/app.jar"]
