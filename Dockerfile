# Estágio 1: Build
FROM maven:3.9.11-amazoncorretto-24 AS build
LABEL authors="nobru"
WORKDIR /app
COPY . .
RUN mvn clean package -DskipTests

# Estágio 2: Execução
FROM amazoncorretto:24-al2023-headless
WORKDIR /app

# O healthcheck do compose usa curl, que já vem no Amazon Linux 2023 (o CI confere)

# Copia o JAR do estágio de build de forma dinâmica
COPY --from=build /app/target/*.jar app.jar

ENV SPRING_DATASOURCE_URL=${SPRING_DATASOURCE_URL}
ENV SPRING_DATASOURCE_USERNAME=${SPRING_DATASOURCE_USERNAME}
ENV SPRING_DATASOURCE_PASSWORD=${SPRING_DATASOURCE_PASSWORD}
ENV OPENAI_API_KEY=${OPENAI_API_KEY}
ENV TWILIO_ACCOUNT_SID=${TWILIO_ACCOUNT_SID}
ENV TWILIO_AUTH_TOKEN=${TWILIO_AUTH_TOKEN}
ENV TWILIO_WHATSAPP_NUMBER=${TWILIO_WHATSAPP_NUMBER}

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]