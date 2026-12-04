# ---- build stage: compile and test with a full JDK ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY src ./src
COPY lib ./lib
COPY data ./data
COPY build.sh .
RUN ./build.sh

# ---- runtime stage: small JRE image, non-root user ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 appuser
COPY --from=build /app/build/logismart-optimizer.jar app.jar
COPY data/delivery_dataset.xlsx data/delivery_dataset.xlsx
USER appuser
ENV PORT=8080 \
    DATA_FILE=data/delivery_dataset.xlsx \
    PLANNING_DAYS=10 \
    MAX_ZONES_PER_TRIP=3 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
