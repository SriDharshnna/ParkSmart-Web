# ParkSmart web hosting image: compiles the original Java sources plus the
# web entry point (smartparking.web.WebMain) and runs it on $PORT.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY src ./src
RUN mkdir -p build \
 && find src -name '*.java' -print0 | xargs -0 javac -d build \
 && jar --create --file ParkSmartWeb.jar --main-class smartparking.web.WebMain -C build .

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/ParkSmartWeb.jar ./ParkSmartWeb.jar
ENV PORT=8080
EXPOSE 8080
CMD ["java", "-jar", "ParkSmartWeb.jar"]
