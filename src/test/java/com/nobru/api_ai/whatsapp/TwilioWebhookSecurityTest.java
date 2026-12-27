package com.nobru.api_ai.whatsapp;

import com.nobru.api_ai.whatsapp.usecase.ProcessMessageWhatsApp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Values below come from src/test/resources/application.properties (fake, test-only).
 * The AI/Twilio processing is mocked: nothing external is contacted.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class TwilioWebhookSecurityTest {

    private static final String AUTH_TOKEN = "test-twilio-auth-token";
    private static final String WEBHOOK_URL = "https://test.local/whatsapp/callback";
    private static final String ACCOUNT_SID = "AC00000000000000000000000000000000";
    private static final String TO = "whatsapp:+15550001111";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProcessMessageWhatsApp processMessageWhatsApp;

    @BeforeEach
    void resetMock() {
        clearInvocations(processMessageWhatsApp);
    }

    @Test
    void missingSignatureIsRejectedWith403AndNotProcessed() throws Exception {
        mockMvc.perform(webhook(validParams(), null))
                .andExpect(status().isForbidden());

        verify(processMessageWhatsApp, never()).execute(anyMap());
    }

    @Test
    void forgedSignatureIsRejectedWith403AndNotProcessed() throws Exception {
        mockMvc.perform(webhook(validParams(), "Zm9yZ2VkLXNpZ25hdHVyZQ=="))
                .andExpect(status().isForbidden());

        verify(processMessageWhatsApp, never()).execute(anyMap());
    }

    @Test
    void signatureComputedWithAnotherUrlIsRejected() throws Exception {
        Map<String, String> params = validParams();
        String signature = sign("https://attacker.example/whatsapp/callback", params, AUTH_TOKEN);

        mockMvc.perform(webhook(params, signature)).andExpect(status().isForbidden());
        verify(processMessageWhatsApp, never()).execute(anyMap());
    }

    @Test
    void validSignatureButForeignAccountSidIsRejected() throws Exception {
        Map<String, String> params = validParams();
        params.put("AccountSid", "AC99999999999999999999999999999999");

        mockMvc.perform(webhook(params, sign(WEBHOOK_URL, params, AUTH_TOKEN)))
                .andExpect(status().isForbidden());
        verify(processMessageWhatsApp, never()).execute(anyMap());
    }

    @Test
    void validSignatureButForeignDestinationNumberIsRejected() throws Exception {
        Map<String, String> params = validParams();
        params.put("To", "whatsapp:+15559999999");

        mockMvc.perform(webhook(params, sign(WEBHOOK_URL, params, AUTH_TOKEN)))
                .andExpect(status().isForbidden());
        verify(processMessageWhatsApp, never()).execute(anyMap());
    }

    @Test
    void validSignatureIsProcessed() throws Exception {
        Map<String, String> params = validParams();

        mockMvc.perform(webhook(params, sign(WEBHOOK_URL, params, AUTH_TOKEN)))
                .andExpect(status().isOk());

        verify(processMessageWhatsApp).execute(argThat(p ->
                "SM123".equals(p.get("MessageSid")) && "Oi, quero cortar o cabelo".equals(p.get("Body"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SM0123456789abcdef0123456789abcdef", "MM0123456789ABCDEF0123456789ABCDEF"})
    void rejectedCallIsLoggedWithAWellFormedMessageSid(String messageSid, CapturedOutput output) throws Exception {
        rejectForged(messageSid);

        assertThat(output).contains("MessageSid=" + messageSid);
    }

    @ParameterizedTest
    @MethodSource("otherMessageSids")
    void rejectedCallIsLoggedAsUnknownForAnyOtherMessageSid(String messageSid, CapturedOutput output) throws Exception {
        rejectForged(messageSid);

        assertThat(output)
                .contains("(invalid signature). MessageSid=unknown")
                .doesNotContain(messageSid);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectedCallWithoutMessageSidIsLoggedAsUnknown(String messageSid, CapturedOutput output) throws Exception {
        rejectForged(messageSid);

        assertThat(output).contains("(invalid signature). MessageSid=unknown");
    }

    static Stream<String> otherMessageSids() {
        String valid = "SMfedcba9876543210fedcba9876543210";
        return Stream.of(
                "SM-short",
                "XXfedcba9876543210fedcba9876543210",
                "SMzzzzba9876543210fedcba9876543210",
                valid + "0",
                valid + "\n",
                valid + "\nsecond line",
                "A".repeat(5000));
    }

    private void rejectForged(String messageSid) throws Exception {
        Map<String, String> params = validParams();
        if (messageSid == null) {
            params.remove("MessageSid");
        } else {
            params.put("MessageSid", messageSid);
        }

        mockMvc.perform(webhook(params, "Zm9yZ2VkLXNpZ25hdHVyZQ=="))
                .andExpect(status().isForbidden());
    }

    private static Map<String, String> validParams() {
        Map<String, String> params = new TreeMap<>();
        params.put("MessageSid", "SM123");
        params.put("AccountSid", ACCOUNT_SID);
        params.put("From", "whatsapp:+5511999990000");
        params.put("To", TO);
        params.put("Body", "Oi, quero cortar o cabelo");
        return params;
    }

    private static MockHttpServletRequestBuilder webhook(Map<String, String> params, String signature) {
        MockHttpServletRequestBuilder request = post("/whatsapp/callback")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED);
        params.forEach(request::param);
        if (signature != null) request.header("X-Twilio-Signature", signature);
        return request;
    }

    /** Twilio's algorithm: Base64(HMAC-SHA1(authToken, url + sorted(key + value))). */
    private static String sign(String url, Map<String, String> params, String authToken) throws Exception {
        StringBuilder data = new StringBuilder(url);
        new TreeMap<>(params).forEach((k, v) -> data.append(k).append(v));
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(authToken.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return Base64.getEncoder().encodeToString(mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)));
    }
}
