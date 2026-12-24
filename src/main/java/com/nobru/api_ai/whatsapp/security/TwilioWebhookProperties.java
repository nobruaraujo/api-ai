package com.nobru.api_ai.whatsapp.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "twilio")
@Getter
@Setter
public class TwilioWebhookProperties {

    private Account account = new Account();
    private Auth auth = new Auth();
    private Whatsapp whatsapp = new Whatsapp();
    private Webhook webhook = new Webhook();

    @Getter
    @Setter
    public static class Account {
        private String sid;
    }

    @Getter
    @Setter
    public static class Auth {
        private String token;
    }

    @Getter
    @Setter
    public static class Whatsapp {
        private String number;
    }

    @Getter
    @Setter
    public static class Webhook {
        private String url;
    }
}
