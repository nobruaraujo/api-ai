package com.nobru.api_ai.whatsapp.domain.dto;

public record IncomingWhatsAppMessage(String messageSid, String userWhatsAppPhone, String body) {
}
