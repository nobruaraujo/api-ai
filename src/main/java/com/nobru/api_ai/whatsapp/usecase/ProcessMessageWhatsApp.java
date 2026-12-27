package com.nobru.api_ai.whatsapp.usecase;

import com.nobru.api_ai.api.utils.ExceptionSummary;
import com.nobru.api_ai.whatsapp.domain.dto.IncomingWhatsAppMessage;
import com.nobru.api_ai.whatsapp.gateway.ChatAIProcessor;
import com.nobru.api_ai.whatsapp.gateway.MessageSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@RequiredArgsConstructor
@Service
public class ProcessMessageWhatsApp {

    private final ChatAIProcessor chatAIProcessor;
    private final MessageSender messageSender;

    public void execute(Map<String, String> params) {
        String userPhone = params.get("From").replace("whatsapp:+", "");
        String body = params.get("Body");
        String messageSid = params.getOrDefault("MessageSid", "unknown");

        String response = chatAIProcessor.processMessage(new IncomingWhatsAppMessage(messageSid, userPhone, body));
        try {
            messageSender.sendWhatsAppMessage(userPhone, response);
        } catch (RuntimeException e) {
            log.error("Error sending reply. MessageSid={} {}", messageSid, ExceptionSummary.of(e));
            // The cause is deliberately not chained: the web server logs whatever leaves this method,
            // and provider messages are free text.
            throw new IllegalStateException("WhatsApp reply could not be sent");
        }
    }
}
