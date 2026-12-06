FROM eclipse-temurin:21-jre-noble
WORKDIR /app
COPY target/release-signal.jar ./release-signal.jar
ENV APP_BIND=0.0.0.0 PORT=8081
EXPOSE 8081
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/release-signal.jar"]
