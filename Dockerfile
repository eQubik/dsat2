# syntax=docker/dockerfile:1

# DSAT standard bundle as an image (decision 9.1, option 5).
#   docker build -t dsat .
#   docker run --rm -v "$PWD/tests:/work/tests" dsat tests/env.json tests/scenario.json
#   docker run --rm -v dsat-plugins:/opt/dsat/plugins dsat plugin add <plugin>
# The bundle has no browser: Selenium scenarios talk to a Selenium Grid (see docker/docker-compose.yml).

FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY . .
RUN mvn -B -q -DskipTests -DskipITs -pl dsat-dist -am package \
 && cp dsat-dist/target/dsat-dist-*.jar /dsat.jar

FROM eclipse-temurin:25-jre
# The bundle looks for a plugins folder next to its jar, so plug-ins added with "plugin add" or mounted as a
# volume at /opt/dsat/plugins are picked up without an argument.
RUN useradd --system --create-home --uid 10001 dsat \
 && mkdir -p /opt/dsat/plugins /work/results \
 && chown -R dsat /opt/dsat/plugins /work
COPY --from=build /dsat.jar /opt/dsat/dsat.jar
USER dsat
WORKDIR /work
VOLUME ["/opt/dsat/plugins"]
ENTRYPOINT ["java", "-jar", "/opt/dsat/dsat.jar"]
