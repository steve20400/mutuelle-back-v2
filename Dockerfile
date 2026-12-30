# Stage 1: Build the application
FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# Pre-download dependencies into a cached layer. Only an optimisation: if Maven Central
# answers badly at that moment, the real build below downloads whatever is still missing.
# « serviceUnavailable » enumere les codes HTTP sur lesquels Maven reessaie. Par defaut il
# n'y a que 503 et 504 : un 429 « trop de requetes » de Maven Central fait donc echouer la
# construction du premier coup, alors qu'une seconde d'attente suffirait. C'est arrive deux
# fois les 27 et 29 decembre, sur du code par ailleurs correct.
ARG MAVEN_RETRIES="-Daether.connector.http.retryHandler.count=6 \
    -Daether.connector.http.retryHandler.serviceUnavailable=429,502,503,504 \
    -Daether.connector.requestTimeout=120000"
RUN mvn -B $MAVEN_RETRIES dependency:go-offline || echo "go-offline incomplete, continuing"
COPY src ./src
RUN mvn -B $MAVEN_RETRIES package -DskipTests

# Stage 2: Create the runtime image
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
# Add a non-root user for security
RUN addgroup --system spring && adduser --system spring --ingroup spring
USER spring:spring
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
