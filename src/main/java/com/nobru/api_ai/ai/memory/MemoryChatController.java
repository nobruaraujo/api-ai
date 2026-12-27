package com.nobru.api_ai.ai.memory;

import com.nobru.api_ai.ai.chat.ChatMessageResponse;
import com.nobru.api_ai.ai.chat.Chat;
import com.nobru.api_ai.whatsapp.domain.dto.IncomingWhatsAppMessage;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_MEMORY_CHAT;

// Blocked by SecurityConfig (denyAll) and by Nginx (404): kept out of the public contract.
@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping(ROOT_API_MEMORY_CHAT)
public class MemoryChatController {

    private final MemoryChatService memoryChatService;

    @PostMapping("/send")
    public ChatMessageResponse sendMessageToOpenAI(@RequestBody Chat chat) {
        String response = memoryChatService.processMessage(
                new IncomingWhatsAppMessage("unknown", chat.phoneNumber(), chat.message()));
        return new ChatMessageResponse(response);
    }
}
