package com.nobru.api_ai.logging;

import com.nobru.api_ai.api.exception.MemoryChatServiceException;
import com.nobru.api_ai.whatsapp.domain.dto.IncomingWhatsAppMessage;
import com.nobru.api_ai.whatsapp.gateway.ChatAIProcessor;
import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Boots with the production application.properties, which the test one would otherwise replace, so
 * that the log settings under test are the deployed ones. The real AI client talks to a local server.
 * The inline properties only stand in for the environment and swap PostgreSQL for H2.
 */
@SpringBootTest(
        args = "--spring.config.location=file:src/main/resources/application.properties",
        properties = {
                "SPRING_DATASOURCE_URL=jdbc:h2:mem:production_settings;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;IGNORE_UNKNOWN_SETTINGS=TRUE",
                "SPRING_DATASOURCE_USERNAME=sa",
                "SPRING_DATASOURCE_PASSWORD=",
                "OPENAI_API_KEY=test-openai-key",
                "TWILIO_ACCOUNT_SID=AC00000000000000000000000000000000",
                "TWILIO_AUTH_TOKEN=test-twilio-auth-token",
                "TWILIO_WHATSAPP_NUMBER=whatsapp:+15550001111",
                "AUTH_JWT_SECRET=test-only-secret-value-with-at-least-32-bytes-0123456789",
                "AUTH_BOOTSTRAP_BUSINESS_NAME=",
                "AUTH_BOOTSTRAP_ADMIN_EMAIL=",
                "AUTH_BOOTSTRAP_ADMIN_PASSWORD=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.docker.compose.enabled=false",
                "spring.ai.retry.max-attempts=2",
                "spring.ai.retry.backoff.initial-interval=1ms"
        })
@ExtendWith(OutputCaptureExtension.class)
class ProductionLoggingTest {

    private static final String PHONE = "5511999990000";
    private static final String PROVIDER_DETAIL = "fictitious-provider-detail";

    private static final HttpServer AI_SERVER = startServer();
    private static volatile int status;
    private static volatile String responseBody;

    @Autowired
    private ChatAIProcessor chat;

    @Autowired
    private DataSource dataSource;

    @DynamicPropertySource
    static void aiServer(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.openai.base-url", () -> "http://127.0.0.1:" + AI_SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        AI_SERVER.stop(0);
    }

    /** A 200 response without "choices", with an empty list of them, and with no body at all. */
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"id\":\"test\",\"object\":\"chat.completion\",\"created\":0,\"model\":\"test\"}",
            "{\"id\":\"test\",\"object\":\"chat.completion\",\"created\":0,\"model\":\"test\",\"choices\":[]}",
            ""
    })
    void emptyAiReplyIsLoggedByMessageSid(String body, CapturedOutput output) {
        respond(200, completion("fictitious earlier reply"));
        assertThat(process("SM-before", "fictitious earlier question")).isEqualTo("fictitious earlier reply");

        respond(200, body);
        assertThat(process("SM-empty", "fictitious current question")).isNull();

        assertThat(output)
                .contains("The AI model returned an empty reply. MessageSid=SM-empty")
                .doesNotContain(PHONE, "fictitious earlier question", "fictitious earlier reply",
                        "fictitious current question");
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 429, 500})
    void aiProviderErrorIsLoggedByStatus(int errorStatus, CapturedOutput output) {
        respond(errorStatus, "{\"error\":{\"message\":\"" + PROVIDER_DETAIL + "\"}}");

        assertThatThrownBy(() -> process("SM-error-" + errorStatus, "fictitious question"))
                .isInstanceOf(MemoryChatServiceException.class);

        assertThat(output)
                .containsPattern("MessageSid=SM-error-" + errorStatus + " .*providerStatus=" + errorStatus)
                .doesNotContain(PHONE, PROVIDER_DETAIL, "fictitious question");
    }

    @Test
    void databaseDriverSettingsAreApplied() {
        assertThat(((HikariDataSource) dataSource).getDataSourceProperties())
                .containsEntry("logServerErrorDetail", "false");
    }

    private String process(String messageSid, String text) {
        return chat.processMessage(new IncomingWhatsAppMessage(messageSid, PHONE, text));
    }

    private static void respond(int newStatus, String newBody) {
        status = newStatus;
        responseBody = newBody;
    }

    private static String completion(String content) {
        return "{\"id\":\"test\",\"object\":\"chat.completion\",\"created\":0,\"model\":\"test\",\"choices\":"
                + "[{\"index\":0,\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\",\"content\":\""
                + content + "\"}}]}";
    }

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
