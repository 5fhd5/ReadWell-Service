FROM eclipse-temurin:21-jre

RUN apt-get update \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 --create-home readwell
WORKDIR /app
COPY --chown=readwell:readwell build/release/readwell-server-1.0.0-all.jar /app/readwell-server.jar

USER readwell
EXPOSE 8080
ENV READWELL_HOST=0.0.0.0
ENV READWELL_DB_PATH=/app/data/readwell.db

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/readwell-server.jar"]

