package com.auctionlive.auth;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClientException;

/** Sends transactional email through Resend's HTTPS API (Railway SMTP ports are not required). */
@Service
public class ResendEmailService {
    private static final Logger log = LoggerFactory.getLogger(ResendEmailService.class);
    private final RestClient client;
    private final String apiKey;
    private final String from;

    public ResendEmailService(
            RestClient.Builder builder,
            @Value("${RESEND_API_KEY:}") String apiKey,
            @Value("${RESEND_FROM_EMAIL:AuctionLive <onboarding@resend.dev>}") String from) {
        this.client = builder.baseUrl("https://api.resend.com").build();
        this.apiKey = apiKey;
        this.from = from;
    }

    public void send(String recipient, String subject, String text) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("RESEND_API_KEY is not configured");
        }
        Map<String, Object> payload = Map.of(
                "from", from,
                "to", List.of(recipient),
                "subject", subject,
                "text", text);
        try {
            client.post()
                    .uri("/emails")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + apiKey)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.error("Resend API rejected email: HTTP {}", ex.getStatusCode().value());
            throw new IllegalStateException("Resend rejected the email request (HTTP " + ex.getStatusCode().value() + ")", ex);
        } catch (RestClientException ex) {
            log.error("Resend API request failed: {}", ex.getMessage());
            throw new IllegalStateException("Could not reach Resend email API", ex);
        }
    }
}
