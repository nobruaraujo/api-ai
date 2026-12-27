package com.nobru.api_ai.ai.memory;

import com.nobru.api_ai.ai.persona.PersonaConfig;
import com.nobru.api_ai.api.exception.MemoryChatServiceException;
import com.nobru.api_ai.api.tools.BarberTools;
import com.nobru.api_ai.api.utils.ExceptionSummary;
import com.nobru.api_ai.whatsapp.domain.dto.IncomingWhatsAppMessage;
import com.nobru.api_ai.whatsapp.gateway.ChatAIProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import static com.nobru.api_ai.ai.persona.PersonaConfig.SYSTEM_PROMPT;

@Slf4j
@Service
public class MemoryChatService implements ChatAIProcessor {

    private final ChatClient chatClient;

    public MemoryChatService(ChatClient.Builder chatClientBuilder, ChatMemory chatMemory, BarberTools barberTools) {
        this.chatClient = chatClientBuilder
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultSystem(PersonaConfig.SYSTEM_PERSONA)
                .defaultTools(barberTools)
                .build();
    }

    @Override
    public String processMessage(IncomingWhatsAppMessage message) {
        try {
            log.info("Processing message. MessageSid={}", message.messageSid());
            String reply = this.chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, message.userWhatsAppPhone()))
                    .user(message.body())
                    .call()
                    .content();
            if (!StringUtils.hasText(reply)) {
                log.warn("The AI model returned an empty reply. MessageSid={}", message.messageSid());
            }
            return reply;
        } catch (Exception e) {
            log.error("Error processing message. MessageSid={} {}", message.messageSid(), ExceptionSummary.of(e));
            throw new MemoryChatServiceException("Desculpe, ocorreu um erro ao processar sua mensagem. Por favor, tente novamente mais tarde.");
        }
    }
}
