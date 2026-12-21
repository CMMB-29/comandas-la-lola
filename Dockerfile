FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY . .
RUN mvn -q clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /app/target/*.jar app.jar
ENV TZ=America/Lima
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java -Xmx300m -XX:+UseSerialGC -Djava.awt.headless=true -Duser.timezone=America/Lima -Dserver.port=${PORT:-8080} -jar app.jar"]