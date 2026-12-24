package com.nobru.api_ai.whatsapp.webhook;

import com.nobru.api_ai.whatsapp.usecase.ProcessMessageWhatsApp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.SchemaProperty;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Slf4j
@RequiredArgsConstructor
@Tag(name = "Interno: Twilio", description = "Chamado apenas pela Twilio. O frontend não usa.")
public class TwilioWebhook {

    private final ProcessMessageWhatsApp processMessageWhatsApp;

    @PostMapping(value = "/whatsapp/callback", produces = MediaType.APPLICATION_XML_VALUE)
    @SecurityRequirements
    @Operation(summary = "Webhook de mensagens do WhatsApp",
            description = "Exige `X-Twilio-Signature` válida calculada sobre a URL pública exata do webhook, "
                    + "além de `AccountSid` e `To` iguais aos configurados.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    mediaType = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
                    schemaProperties = {
                            @SchemaProperty(name = "MessageSid", schema = @Schema(type = "string", example = "SM0123456789abcdef")),
                            @SchemaProperty(name = "AccountSid", schema = @Schema(type = "string", example = "AC0123456789abcdef")),
                            @SchemaProperty(name = "From", schema = @Schema(type = "string", example = "whatsapp:+5511999990000")),
                            @SchemaProperty(name = "To", schema = @Schema(type = "string", example = "whatsapp:+15550001111")),
                            @SchemaProperty(name = "Body", schema = @Schema(type = "string", example = "Quero cortar o cabelo amanhã"))
                    })))
    @ApiResponse(responseCode = "200", description = "Mensagem processada", content = @Content)
    @ApiResponse(responseCode = "403", description = "Assinatura ausente ou inválida, AccountSid ou To inesperados", content = @Content)
    public ResponseEntity<Object> receiveWhatsApp(@Parameter(hidden = true) @RequestParam Map<String, String> params) {
        // Never log the body or the sender phone number: MessageSid is the only safe correlator.
        log.info("WhatsApp message received. MessageSid={}", params.getOrDefault("MessageSid", "unknown"));

        processMessageWhatsApp.execute(params);

        return ResponseEntity.ok().build();
    }
}
