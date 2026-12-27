package com.nobru.api_ai.logging;

import com.fasterxml.jackson.databind.JsonNode;
import com.nobru.api_ai.api.domain.Barber;
import com.nobru.api_ai.api.domain.dto.CreateBarberRequest;
import com.nobru.api_ai.api.exception.BarberNotFoundException;
import com.nobru.api_ai.api.exception.EntityAlreadyExistsException;
import com.nobru.api_ai.api.service.BarberService;
import com.nobru.api_ai.api.tools.BarberTools;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import com.nobru.api_ai.whatsapp.gateway.MessageSender;
import com.twilio.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResponseErrorHandler;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Covers what the message flow and the assistant tools write to the log. Runs on a real servlet
 * container so that the container's own log lines are part of the captured output. All data is
 * fictitious; the AI model and the message sender are mocked.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class ApplicationLoggingTest extends AbstractIntegrationTest {

    private static final String PHONE = "5511999990000";
    private static final String TEXT = "Quero cortar o cabelo na sexta";
    private static final String REPLY = "Claro, temos horario as dez";
    private static final String BARBER_NAME = "FULANO DE TESTE";
    private static final String UNKNOWN_NAME = "BELTRANO DE TESTE";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private BarberTools barberTools;

    @Autowired
    private BarberService barberService;

    @Autowired
    private ResponseErrorHandler aiErrorHandler;

    @MockitoBean
    private ChatModel chatModel;

    @MockitoBean
    private MessageSender messageSender;

    @Test
    void processedMessageIsLoggedByMessageSid(CapturedOutput output) throws Exception {
        modelReplies();

        ResponseEntity<String> response = callWebhook("SM-ok", true);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNull();
        verify(messageSender).sendWhatsAppMessage(PHONE, REPLY);
        assertThat(output).contains("SM-ok").doesNotContain(PHONE, TEXT, REPLY);
    }

    @Test
    void aiFailureIsLoggedByTypeAndOrigin(CapturedOutput output) throws Exception {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            throw new NonTransientAiException("request from " + PHONE + ": " + TEXT,
                    new IllegalStateException("Could not handle '" + TEXT + "' from " + PHONE));
        });

        ResponseEntity<String> response = callWebhook("SM-ai", true);

        assertError(response, "Desculpe, ocorreu um erro ao processar sua mensagem. Por favor, tente novamente mais tarde.");
        assertThat(output)
                .contains("SM-ai", NonTransientAiException.class.getName(), IllegalStateException.class.getName(),
                        "at=com.nobru.api_ai.")
                .doesNotContain(PHONE, TEXT);
    }

    /** The exception is built by the auto-configured handler, so the message format is the real one. */
    @ParameterizedTest
    @ValueSource(ints = {401, 429, 500})
    void aiProviderStatusIsLogged(int status, CapturedOutput output) throws Exception {
        byte[] providerBody = ("request from " + PHONE + ": " + TEXT).getBytes(StandardCharsets.UTF_8);
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            aiErrorHandler.handleError(URI.create("http://ai.test"), HttpMethod.POST,
                    new MockClientHttpResponse(providerBody, HttpStatus.valueOf(status)));
            return null;
        });

        ResponseEntity<String> response = callWebhook("SM-status", true);

        assertError(response, "Desculpe, ocorreu um erro ao processar sua mensagem. Por favor, tente novamente mais tarde.");
        assertThat(output)
                .contains("SM-status", "AiException", "providerStatus=" + status)
                .doesNotContain(PHONE, TEXT);
    }

    @Test
    void deliveryFailureIsLoggedByTypeAndProviderCode(CapturedOutput output) throws Exception {
        modelReplies();
        doAnswer(invocation -> {
            throw new ApiException("The 'To' number whatsapp:+" + PHONE + " is not a valid phone number.",
                    21211, "https://www.twilio.com/docs/errors/21211", 400, null);
        }).when(messageSender).sendWhatsAppMessage(PHONE, REPLY);

        ResponseEntity<String> response = callWebhook("SM-send", true);

        assertError(response, "Erro interno do servidor");
        assertThat(output)
                .contains("SM-send", ApiException.class.getName(), "providerCode=21211", "providerStatus=400",
                        "at=com.nobru.api_ai.")
                .doesNotContain(PHONE, TEXT, REPLY);
    }

    @Test
    void rejectedWebhookCallIsLoggedByMessageSid(CapturedOutput output) throws Exception {
        String messageSid = "SM00112233445566778899aabbccddeeff";

        ResponseEntity<String> response = callWebhook(messageSid, false);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(output).contains(messageSid).doesNotContain(PHONE, TEXT);
    }

    @Test
    void assistantToolsAndBarberCreationLogOnlyIds(CapturedOutput output) {
        Long businessId = testData.business("Barbearia A").getId();
        Barber barber = barberRepository.save(new Barber(businessId, BARBER_NAME));

        assertThat(barberTools.listarBarbeiros()).containsExactly(BARBER_NAME);
        assertThat(barberTools.buscarBarbeiroPorNome(BARBER_NAME.toLowerCase())).isEqualTo(barber.getId());
        assertThatThrownBy(() -> barberTools.buscarBarbeiroPorNome(UNKNOWN_NAME.toLowerCase()))
                .isInstanceOf(BarberNotFoundException.class);
        assertThatThrownBy(() -> barberService.createBarber(businessId,
                new CreateBarberRequest(BARBER_NAME.toLowerCase())))
                .isInstanceOf(EntityAlreadyExistsException.class);

        assertThat(output).contains(List.of(barber.getId()).toString());
        assertThat(output.getAll()).doesNotContainIgnoringCase(BARBER_NAME).doesNotContainIgnoringCase(UNKNOWN_NAME);
    }

    private void modelReplies() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(REPLY)))));
    }

    private void assertError(ResponseEntity<String> response, String message) throws Exception {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_JSON)).isTrue();
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.fieldNames()).toIterable().containsExactlyInAnyOrder("status", "message", "timestamp");
        assertThat(body.get("status").asText()).isEqualTo("Internal Server Error");
        assertThat(body.get("message").asText()).isEqualTo(message);
    }

    private ResponseEntity<String> callWebhook(String messageSid, boolean signed) throws Exception {
        Map<String, String> params = new TreeMap<>(Map.of(
                "MessageSid", messageSid,
                "AccountSid", "AC00000000000000000000000000000000",
                "From", "whatsapp:+" + PHONE,
                "To", "whatsapp:+15550001111",
                "Body", TEXT));

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        params.forEach(form::add);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setAccept(List.of(MediaType.ALL));
        headers.set("X-Twilio-Signature", signed ? sign(params) : "Zm9yZ2VkLXNpZ25hdHVyZQ==");

        return rest.postForEntity("/whatsapp/callback", new HttpEntity<>(form, headers), String.class);
    }

    /** Twilio's algorithm: Base64(HMAC-SHA1(authToken, url + sorted(key + value))). */
    private static String sign(Map<String, String> params) throws Exception {
        StringBuilder data = new StringBuilder("https://test.local/whatsapp/callback");
        params.forEach((key, value) -> data.append(key).append(value));
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec("test-twilio-auth-token".getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return Base64.getEncoder().encodeToString(mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)));
    }
}
